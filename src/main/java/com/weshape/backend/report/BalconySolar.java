package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Balcony (plug-in) solar, decided with Timi on 2026-11-22 (docs/decisions/2026-11-22-balcony-solar.md):
 *
 * <ul>
 *   <li>a small balcony or wall (1–2 m wide) takes one panel, a large one (3 m or more) two, about
 *       {@link #PANEL_W} W each, behind an inverter of at most {@link #INVERTER_W} W;</li>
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
    /** The plug-in limit where there is one (Germany, Austria, the Netherlands, France, Belgium, the UK) [S18]. */
    public static final double INVERTER_W = 800;
    /** A one-panel set: from €175 (400 W) [E5] to about €350 for branded sets [Judgement]. */
    public static final Range ONE_PANEL_EUR = Range.of(175, 350);
    /** A two-panel (800 W) set: €244–284 cheapest complete sets [E5] to about €600 branded [Judgement]. */
    public static final Range TWO_PANELS_EUR = Range.of(240, 600);

    public enum Status { SHOWN, NO_BALCONY, NO_ELECTRICITY, NO_SOLAR_DATA }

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
                         Rule rule, boolean tenant, double[] monthly) {
    }

    private BalconySolar() {
    }

    /** The PVGIS direction (aspect) of the person's answer; east–west is asked as both. */
    public static int[] aspects(JsonNode answers) {
        return switch (facing(answers)) {
            case "south" -> new int[] {0};
            case "north" -> new int[] {180};
            default -> new int[] {-90, 90};
        };
    }

    static String facing(JsonNode a) {
        JsonNode n = a.get("balconyFacing");
        return n != null && n.isTextual() ? n.asText() : "eastWest";
    }

    /**
     * @param yieldPerKwp  PVGIS kWh per kWp a year for the upright panel (the mean over {@link #aspects}); NaN when not known
     * @param monthlyPerKwp the same per month, January first; null when not known
     */
    public static Result of(JsonNode a, String country, String currency, double electricityKwh, double pricePerKwh,
                            double yieldPerKwp, double[] monthlyPerKwp, CountryTable table) {
        Set<String> spaces = texts(a, "spaces");
        String ownership = text(a, "ownership");
        boolean tenant = "rent".equals(ownership) || "shared".equals(ownership);
        Rule rule = rule(country);
        String facing = facing(a);
        boolean asked = a.has("balconyFacing") && a.get("balconyFacing").isTextual();
        if (!spaces.contains("balcony")) {
            return new Result(Status.NO_BALCONY, 0, 0, null, facing, asked, null, null, null, null, null, currency,
                    null, null, 0, 0, rule, tenant, null);
        }
        int panels = "large".equals(a.path("sizes").path("balcony").path("size").asText()) ? 2 : 1;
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
