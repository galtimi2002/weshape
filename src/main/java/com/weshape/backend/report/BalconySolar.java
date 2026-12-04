package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.RoofPlanes;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.Shading;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Balcony (plug-in) solar, decided with Gál Timea on 2026-11-22 (docs/decisions/2026-11-22-balcony-solar.md):
 *
 * <ul>
 *   <li>a small balcony or wall (1–2 m wide) takes one panel, a large one (3 m or more) two, about
 *       {@link #PANEL_W} W each, behind an inverter of at most the country's plug-in limit ({@link #limitW});
 *       where the limit is too low for two panels, one (the engineer, 2026-12-03: "2 panels; cap by plug-in
 *       limit"; decided with Gál Timea: a limit by country);</li>
 *   <li>the panels hang upright: PVGIS for a panel at 90° facing the way the person said (east–west: the
 *       mean of east and west); no fallback guess when PVGIS cannot be asked;</li>
 *   <li>the set's shop price is the whole price (the person plugs it in): our research, European shops,
 *       November 2026 (docs/research/equipment-prices.md), converted;</li>
 *   <li>for owners and tenants alike, with the country's rules where the expert knows them;</li>
 *   <li>no export; nothing replaced within the 20 years (micro-inverters last 20–25 years, expert).</li>
 * </ul>
 */
public final class BalconySolar {

    /** One panel of today, W [Judgement, WeShape]. */
    public static final double PANEL_W = 430;
    /** The usual plug-in limit (the EU's market design allows up to 800 W; Germany, Austria, the UK...) [S18]. */
    public static final double INVERTER_W = 800;

    /**
     * The plug-in limit of a country, W of the inverter's output (2026-12-03, docs/research/plug-in-limits.md):
     * Switzerland and the Netherlands 600 W; elsewhere 800 W, the usual limit (Germany, Austria, the UK since
     * 27 August 2026, Flanders, Romania for micro-installations under 800 W; France and Spain have no limit of
     * their own) — the report says to check the local rule.
     */
    public static double limitW(String country) {
        return switch (country == null ? "" : country.toUpperCase(Locale.ROOT)) {
            case "CH", "NL" -> 600;
            default -> INVERTER_W;
        };
    }

    /** Panels the limit takes: their power may be up to 10% over the inverter's (two 430 W panels on 800 W). */
    static int panelsUnder(double limitW) {
        return Math.max(1, (int) Math.floor(limitW * 1.1 / PANEL_W));
    }
    /** A one-panel set: from €175 (400 W) [E5] to about €350 for branded sets [Judgement]. */
    public static final Range ONE_PANEL_EUR = Range.of(175, 350);
    /** A two-panel (800 W) set: €244–284 cheapest complete sets [E5] to about €600 branded [Judgement]. */
    public static final Range TWO_PANELS_EUR = Range.of(240, 600);

    /** A balcony this long or longer takes two panels (decision of 2026-11-22: "3 m or more"). */
    public static final double LARGE_BALCONY_M = 3.0;

    /** [NOT_DRAWN]: a balcony was ticked but not drawn on the building (Gál Timea, 2026-12-04). */
    public enum Status { SHOWN, NO_BALCONY, NOT_DRAWN, NO_ELECTRICITY, NO_SOLAR_DATA }

    /** What the rules allow, by what the expert found (expert input v2, section 6). */
    public enum Rule { ALLOWED, REPORTED_NOT_ALLOWED, STATE_BY_STATE, NEEDS_APPROVAL, NEEDS_REGISTRATION, UNKNOWN }

    /**
     * @param yieldPerKwp  kWh per kWp a year for an upright panel facing that way; null when not known
     * @param facingAsked  false for an assessment from before the balcony's direction was asked
     * @param price        in {@code currency}
     */
    public record Result(Status status, int panels, double watts, Double yieldPerKwp, String facing, boolean facingAsked,
                         Range productionKwh, Range usedKwh, Range leftOverKwh, Range savingFirstYear, Range price,
                         String currency, Range simplePayback, Range paybackYears, double netCash20, double co2SavedKg,
                         Rule rule, boolean tenant, double[] monthly, Shading.Result shade) {
        public Result(Status status, int panels, double watts, Double yieldPerKwp, String facing, boolean facingAsked,
                      Range productionKwh, Range usedKwh, Range leftOverKwh, Range savingFirstYear, Range price,
                      String currency, Range simplePayback, Range paybackYears, double netCash20, double co2SavedKg,
                      Rule rule, boolean tenant, double[] monthly) {
            this(status, panels, watts, yieldPerKwp, facing, facingAsked, productionKwh, usedKwh, leftOverKwh, savingFirstYear,
                    price, currency, simplePayback, paybackYears, netCash20, co2SavedKg, rule, tenant, monthly, null);
        }
    }

    private BalconySolar() {
    }

    /**
     * The PVGIS direction (aspect: 0 south, 90 west, −90 east) of the person's balcony: the way the
     * wall of the balcony drawn in the app faces; else their answer, east–west asked as both.
     */
    public static int[] aspects(JsonNode answers) {
        Drawn d = drawn(answers);
        if (d != null) {
            double v = ((d.azimuthDeg() - 180) % 360 + 360) % 360;
            return new int[] {(int) Math.round(v > 180 ? v - 360 : v)};
        }
        return switch (facing(answers)) {
            case "south" -> new int[] {0};
            case "north" -> new int[] {180};
            default -> new int[] {-90, 90};
        };
    }

    static String facing(JsonNode a) {
        Drawn d = drawn(a);
        if (d != null) return RoofPlanes.compassName(d.azimuthDeg());
        JsonNode n = a.get("balconyFacing");
        return n != null && n.isTextual() ? n.asText() : "eastWest";
    }

    /**
     * The balcony drawn in the app's 3D step (Gál Timea, 2026-11-30): the way its wall faces and how long
     * it is, m. With two (a corner flat), the one facing nearest the sun's side (south in the
     * north, north in the south).
     */
    public record Drawn(double azimuthDeg, double lengthM, Shading.Spot spot) {
    }

    /**
     * A balcony's floor is this high on each level, m (as the app draws them); the panels hang about 1 m over it
     * [engineer, 2026-12-03: 3.0 m, the EU average is 2.9 m; before, 4 m].
     */
    static final double LEVEL_M = 3.0;

    /** Where the panels on balcony [b] hang: in front of the middle of it, about 1 m over its floor, facing out. */
    static Shading.Spot spot(java.util.List<double[]> ring, JsonNode b, double azimuthDeg) {
        java.util.List<double[]> r = new java.util.ArrayList<>(ring);
        double area = 0;
        for (int i = 0; i < r.size(); i++) {
            double[] p = r.get(i), q = r.get((i + 1) % r.size());
            area += p[0] * q[1] - q[0] * p[1];
        }
        if (area < 0) java.util.Collections.reverse(r);
        int wall = b.path("wall").asInt(0);
        double[] p0 = r.get(wall), p1 = r.get((wall + 1) % r.size());
        double along = Math.max(0, Math.min(1, b.path("along").asDouble(0.5)));
        double az = Math.toRadians(azimuthDeg), ox = Math.sin(az), oy = Math.cos(az);
        int level = Math.max(1, b.path("level").asInt(1));
        double x = p0[0] + along * (p1[0] - p0[0]) + ox * 0.8, y = p0[1] + along * (p1[1] - p0[1]) + oy * 0.8;
        return new Shading.Spot(x, y, (level - 1) * LEVEL_M + 1.0, ox, oy, 0);
    }

    static Drawn drawn(JsonNode a) {
        JsonNode main = null;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false)) main = b;
        }
        if (main == null || !a.path("balconies").isArray() || a.path("balconies").isEmpty()) return null;
        if (!main.path("id").asText("").equals(a.path("homeFor").asText(null))) return null;
        java.util.List<double[]> lonLat = new java.util.ArrayList<>();
        for (JsonNode p : main.path("outline")) {
            if (p.isArray() && p.size() >= 2) lonLat.add(new double[] {p.get(0).asDouble(), p.get(1).asDouble()});
        }
        if (lonLat.size() < 3) return null;
        java.util.List<double[]> ring = RoofPlanes.metres(lonLat);
        double sunSide = a.path("place").path("lat").asDouble(45) < 0 ? 0 : 180;
        Drawn best = null;
        double bestOff = Double.POSITIVE_INFINITY;
        for (JsonNode b : a.path("balconies")) {
            double az = RoofPlanes.wallAzimuth(ring, b.path("wall").asInt(-1));
            if (Double.isNaN(az)) continue;
            double off = Math.abs(((az - sunSide) % 360 + 540) % 360 - 180);
            if (off < bestOff) {
                bestOff = off;
                best = new Drawn(az, b.path("widthM").asDouble(0), spot(ring, b, az));
            }
        }
        return best;
    }

    /**
     * @param yieldPerKwp  PVGIS kWh per kWp a year for the upright panel (the mean over {@link #aspects}); NaN when not known
     * @param monthlyPerKwp the same per month, January first; null when not known
     */
    public static Result of(JsonNode a, String country, String currency, double electricityKwh, double pricePerKwh,
                            double yieldPerKwp, double[] monthlyPerKwp, CountryTable table) {
        return of(a, country, currency, electricityKwh, pricePerKwh, yieldPerKwp, monthlyPerKwp, table, null);
    }

    /**
     * @param diffuse the diffuse share of the light each month (PVGIS Kd), for the shade on the drawn balcony; null when
     *                not known
     */
    public static Result of(JsonNode a, String country, String currency, double electricityKwh, double pricePerKwh,
                            double yieldPerKwp, double[] monthlyPerKwp, CountryTable table, double[] diffuse) {
        // Shade from the buildings and trees around, on the drawn balcony (Gál Timea, 2026-11-30).
        Shading.Result shade = null;
        Drawn drawnBalcony = drawn(a);
        DrawnScene scene = drawnBalcony == null ? null : DrawnScene.of(a);
        if (scene != null && yieldPerKwp > 0) {
            java.util.List<Shading.Obstacle> around = new java.util.ArrayList<>(scene.obstacles());
            around.add(scene.own());
            shade = Shading.of(java.util.List.of(drawnBalcony.spot()), around, a.path("place").path("lat").asDouble(45),
                    diffuse, monthlyPerKwp);
            yieldPerKwp *= 1 - shade.yearLoss();
            if (monthlyPerKwp != null && monthlyPerKwp.length == 12) {
                double[] m = monthlyPerKwp.clone();
                for (int i = 0; i < 12; i++) m[i] *= 1 - shade.monthLoss()[i];
                monthlyPerKwp = m;
            }
        }
        Result r = plain(a, country, currency, electricityKwh, pricePerKwh, yieldPerKwp, monthlyPerKwp, table);
        return shade == null ? r : new Result(r.status(), r.panels(), r.watts(), r.yieldPerKwp(), r.facing(), r.facingAsked(),
                r.productionKwh(), r.usedKwh(), r.leftOverKwh(), r.savingFirstYear(), r.price(), r.currency(), r.simplePayback(),
                r.paybackYears(), r.netCash20(), r.co2SavedKg(), r.rule(), r.tenant(), r.monthly(), shade);
    }

    private static Result plain(JsonNode a, String country, String currency, double electricityKwh, double pricePerKwh,
                                double yieldPerKwp, double[] monthlyPerKwp, CountryTable table) {
        Set<String> spaces = texts(a, "spaces");
        String ownership = text(a, "ownership");
        boolean tenant = "rent".equals(ownership) || "shared".equals(ownership);
        Rule rule = rule(country);
        String facing = facing(a);
        boolean asked = drawn(a) != null || (a.has("balconyFacing") && a.get("balconyFacing").isTextual());
        if (!spaces.contains("balcony")) {
            return new Result(Status.NO_BALCONY, 0, 0, null, facing, asked, null, null, null, null, null, currency,
                    null, null, 0, 0, rule, tenant, null);
        }
        // Only a balcony drawn on the building counts (Gál Timea, 2026-12-04): its wall gives the way it
        // faces, its length the panels, its floor the shade. Answers from before balconies were drawn (no
        // "balconies" at all) keep the size and facing asked.
        if (a.path("balconies").isArray() && drawn(a) == null) {
            return new Result(Status.NOT_DRAWN, 0, 0, null, facing, asked, null, null, null, null, null, currency,
                    null, null, 0, 0, rule, tenant, null);
        }
        // Two panels on a balcony of 3 m or more; the length drawn decides, else the size button.
        Drawn drawn = drawn(a);
        int panels = drawn != null && drawn.lengthM() > 0 ? (drawn.lengthM() >= LARGE_BALCONY_M ? 2 : 1)
                : "large".equals(a.path("sizes").path("balcony").path("size").asText()) ? 2 : 1;
        panels = Math.min(panels, panelsUnder(limitW(country)));
        double watts = panels * PANEL_W;
        if (!(electricityKwh > 0) || !(pricePerKwh > 0)) {
            return new Result(Status.NO_ELECTRICITY, panels, watts, null, facing, asked, null, null, null, null, null,
                    currency, null, null, 0, 0, rule, tenant, null);
        }
        if (!(yieldPerKwp > 0)) {
            return new Result(Status.NO_SOLAR_DATA, panels, watts, null, facing, asked, null, null, null, null, null,
                    currency, null, null, 0, 0, rule, tenant, null);
        }
        double made = yieldPerKwp * watts / 1000;
        Range production = Range.exactly(made);
        Range used = SelfConsumption.share(made / electricityKwh, 0).times(made);
        used = new Range(Math.min(used.low(), electricityKwh), Math.min(used.typical(), electricityKwh),
                Math.min(used.high(), electricityKwh));
        Range leftOver = new Range(Math.max(0, made - used.high()), Math.max(0, made - used.typical()),
                Math.max(0, made - used.low()));
        Range saving = used.times(pricePerKwh);
        Range eur = panels == 2 ? TWO_PANELS_EUR : ONE_PANEL_EUR;
        String inCurrency = InstalledPrice.convert(eur, "EUR", currency, table).isPresent() ? currency : "USD";
        Range price = InstalledPrice.convert(eur, "EUR", inCurrency, table).orElse(eur);
        Range simple = inCurrency.equals(currency) ? Payback.simple(price, saving) : null;
        Range payback = null;
        double net = 0;
        if (simple != null) {
            Double lo = Payback.years(simple.low() * saving.typical(), saving.typical(), Payback.PV_DEGRADATION, 0, 0);
            Double typ = Payback.years(simple.typical() * saving.typical(), saving.typical(), Payback.PV_DEGRADATION, 0, 0);
            Double hi = Payback.years(simple.high() * saving.typical(), saving.typical(), Payback.PV_DEGRADATION, 0, 0);
            if (typ != null) payback = new Range(lo == null ? typ : lo, typ, hi == null ? Payback.YEARS : hi);
            net = Payback.netCash(price.typical(), saving.typical(), Payback.PV_DEGRADATION, 0, 0);
        }
        double co2 = used.typical() * Co2.electricity(country).gPerKwh().typical() / 1000;
        double[] monthly = null;
        if (monthlyPerKwp != null && monthlyPerKwp.length == 12) {
            monthly = new double[12];
            for (int m = 0; m < 12; m++) monthly[m] = monthlyPerKwp[m] * watts / 1000;
        }
        return new Result(Status.SHOWN, panels, watts, yieldPerKwp, facing, asked, production, used, leftOver, saving,
                price, inCurrency, simple, payback, net, co2, rule, tenant, monthly);
    }

    /** The expert's findings on plug-in solar (expert input v2, section 6, [S18][S31][S32]). */
    static Rule rule(String country) {
        String c = country == null ? "" : country.toUpperCase(Locale.ROOT);
        return switch (c) {
            case "DE", "AT", "NL", "FR", "BE", "GB" -> Rule.ALLOWED;
            case "HU", "SE" -> Rule.REPORTED_NOT_ALLOWED;
            case "US" -> Rule.STATE_BY_STATE;
            case "ZA" -> Rule.NEEDS_REGISTRATION;
            case "AR", "BO", "BR", "CL", "CO", "CR", "CU", "DO", "EC", "GT", "HN", "MX", "NI", "PA", "PE", "PY", "SV",
                    "UY", "VE" -> Rule.NEEDS_APPROVAL;
            default -> Rule.UNKNOWN;
        };
    }

    private static String text(JsonNode a, String field) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : "";
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
