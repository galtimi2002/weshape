package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.KeptFree;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.RoofPlanes;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.Shading;
import com.weshape.backend.calc.SolarPv;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rooftop solar for the home, in two sizes, decided with Gál Timea on 2026-11-22
 * (docs/decisions/2026-11-22-rooftop-solar.md):
 *
 * <ul>
 *   <li><b>Daytime</b>: makes a third of the year's electricity, so most of it (60–90%) is used as it is
 *       made [JRC 2014]; <b>yearly</b>: makes the year's electricity. Both only as far as the roof allows.</li>
 *   <li>No export: what the home does not use is left over, worth nothing in the money (the person can
 *       store it or use it); the report says how much.</li>
 *   <li>The roof: the part facing the chosen way (a gable half, a hip third, a flat roof whole, an
 *       east–west gable both halves), less a chimney or a window with their margins; a part kept free for
 *       any other reason is taken to be the good side.</li>
 *   <li>Equipment price from European shops ({@link InstalledPrice}), no installation; the inverter again in year 12
 *       at {@link #INVERTER_SHARE} of the price; the price of electricity +3% a year; the panels −0.5% a year.</li>
 *   <li>Upkeep is not counted in money; the report says what it needs.</li>
 * </ul>
 */
public final class RooftopSolar {

    /** The inverter bought again in this year [expert input, section 11: inverter life 12 years]. */
    public static final int INVERTER_YEAR = 12;
    /** Its price as a share of the system's [Judgement, WeShape, decided with Gál Timea]. */
    public static final double INVERTER_SHARE = 0.15;
    /** The daytime size makes this share of the year's electricity [Decided with Gál Timea]. */
    public static final double DAYTIME_RATIO = 1.0 / 3;
    /** Smaller than this does not make a rooftop system [Judgement, WeShape: two or three panels]. */
    public static final double MIN_KWP = 0.8;
    /** Roof sizes on the app's buttons, m². */
    static final double SMALL_ROOF_M2 = 30, MEDIUM_ROOF_M2 = 60, LARGE_ROOF_M2 = 100;

    public enum Status { SHOWN, NO_ROOF, ROOF_KEPT_FREE, ROOF_TOO_SMALL, NOT_OWNER, NO_ELECTRICITY, NO_SOLAR_DATA }

    public enum Size { DAYTIME, YEARLY, YEARLY_WITH_BATTERY }

    /** A hybrid inverter (to keep the home on in a cut) costs this much more than a plain one, of the solar price
     * [Judgement, WeShape, decided with Gál Timea]. */
    public static final double HYBRID_EXTRA = 0.10;
    /** Battery for the left-over: kWh per kWp [Luthander 2015: little more gain beyond 0.5–1; decided with Gál Timea]. */
    public static final double BATTERY_KWH_PER_KWP = 1.0;
    /** A home battery (LFP) is bought again in this year, at today's price [expert: 12 years, 10–15; decided with Gál Timea]. */
    public static final int BATTERY_YEAR = 12;

    /**
     * One size.
     *
     * @param roofLimited  smaller than wanted because the roof is not larger
     * @param paybackYears null when it does not pay back within 20 years
     */
    public record Variant(Size size, double kWp, boolean roofLimited, Range productionKwh, Range usedKwh,
                          Range leftOverKwh, Range savingFirstYear, Range price, Range simplePayback,
                          Range paybackYears, double netCash20, double inverterCost, double co2SavedKg,
                          Battery battery) {
    }

    /**
     * The battery of the third size.
     *
     * @param kwh          its capacity
     * @param forCuts      larger than the left-over needs, because of the power cuts
     * @param price        equipment, in the solar price's currency
     * @param cost         its price in year 12 (bought again at today's price)
     * @param backupHours  how long it keeps the essentials (fridge, lights, router: 5–10 kWh a day) on in a cut
     */
    public record Battery(double kwh, boolean forCuts, com.weshape.backend.calc.Battery.Advice advice, Range price,
                          double cost, Range backupHours) {
    }

    /**
     * @param roofPlaneM2  the roof area facing the chosen way, after what was taken off
     * @param roofNotes    what was taken off, for the report
     * @param yieldPerKwp  kWh per kWp a year on this roof
     */
    public record Result(Status status, double roofPlaneM2, Range roofKwp, List<String> roofNotes, Range yieldPerKwp,
                         InstalledPrice.PerWatt perWatt, List<Variant> variants, Shading.Result shade) {
        public Result(Status status, double roofPlaneM2, Range roofKwp, List<String> roofNotes, Range yieldPerKwp,
                      InstalledPrice.PerWatt perWatt, List<Variant> variants) {
            this(status, roofPlaneM2, roofKwp, roofNotes, yieldPerKwp, perWatt, variants, null);
        }
    }

    private final JsonNode a;
    private final ReportFormat f;
    /** The way the planes used face, when the roof drawn in the app decided it. */
    private SolarPv.Facing chosen;
    /** The roof drawn and the planes used, for the shade. */
    private RoofPlanes.Roof drawnRoof;
    private final java.util.Set<Integer> chosenPlanes = new java.util.HashSet<>();

    private RooftopSolar(JsonNode answers, ReportFormat format) {
        this.a = answers;
        this.f = format;
    }

    /**
     * @param electricityKwh the year's electricity the person wants to replace (the baseline); 0 for none
     * @param pricePerKwh    their own price per kWh
     * @param pvout          PVGIS kWh per kWp a year at the best tilt; NaN when not known
     */
    public static Result of(JsonNode answers, ReportFormat format, String country, String currency, double latitude,
                            double electricityKwh, double pricePerKwh, double pvout, CountryTable table) {
        return of(answers, format, country, currency, latitude, electricityKwh, pricePerKwh, pvout, table, null, null);
    }

    /**
     * @param diffuse           the diffuse share of the light each month (PVGIS Kd), for the shade; null when not known
     * @param monthlyProduction PVGIS kWh per kWp each month, to weigh the months' shade; null when not known
     */
    public static Result of(JsonNode answers, ReportFormat format, String country, String currency, double latitude,
                            double electricityKwh, double pricePerKwh, double pvout, CountryTable table, double[] diffuse,
                            double[] monthlyProduction) {
        RooftopSolar r = new RooftopSolar(answers, format);
        r.diffuse = diffuse;
        r.monthlyProduction = monthlyProduction;
        return r.run(country, currency, latitude, electricityKwh, pricePerKwh, pvout, table);
    }

    private double[] diffuse, monthlyProduction;

    private Result run(String country, String currency, double latitude, double electricityKwh, double pricePerKwh,
                       double pvout, CountryTable table) {
        InstalledPrice.PerWatt perWatt = InstalledPrice.rooftopPvPerWatt(country, currency, table);
        List<String> notes = new ArrayList<>();
        Set<String> spaces = texts(a, "spaces");
        if (!spaces.contains("roof") && !spaces.contains("notSure")) {
            return new Result(Status.NO_ROOF, 0, null, notes, null, perWatt, List.of());
        }
        String ownership = text("ownership");
        if ("rent".equals(ownership) || "shared".equals(ownership)) {
            return new Result(Status.NOT_OWNER, 0, null, notes, null, perWatt, List.of());
        }
        if (!(electricityKwh > 0) || !(pricePerKwh > 0)) {
            return new Result(Status.NO_ELECTRICITY, 0, null, notes, null, perWatt, List.of());
        }
        if (!(pvout > 0)) {
            return new Result(Status.NO_SOLAR_DATA, 0, null, notes, null, perWatt, List.of());
        }
        double plane = roofPlane(notes, latitude);
        if (plane <= 0) {
            return new Result(Status.ROOF_KEPT_FREE, 0, null, notes, null, perWatt, List.of());
        }
        Range roofKwp = SolarPv.kWpOnRoof(plane);
        Range yield = SolarPv.orientationFactor(chosen != null ? chosen : facing(), latitude).times(pvout);
        // Shade from the buildings and trees around, on the planes used (Gál Timea, 2026-11-30).
        Shading.Result shade = shade(latitude, notes);
        if (shade != null) yield = yield.times(1 - shade.yearLoss());
        if (roofKwp.typical() < MIN_KWP) {
            return new Result(Status.ROOF_TOO_SMALL, plane, roofKwp, notes, yield, perWatt, List.of(), shade);
        }
        List<Variant> variants = new ArrayList<>();
        Variant daytime = variant(Size.DAYTIME, DAYTIME_RATIO * electricityKwh / yield.typical(), roofKwp, yield,
                electricityKwh, pricePerKwh, perWatt, country);
        variants.add(daytime);
        Variant yearly = variant(Size.YEARLY, electricityKwh / yield.typical(), roofKwp, yield, electricityKwh,
                pricePerKwh, perWatt, country);
        // When the roof stops both at the same size, there is one size only.
        if (yearly.kWp() > daytime.kWp() + 0.05) variants.add(yearly);
        Variant larger = variants.get(variants.size() - 1);
        variants.add(withBattery(larger, yield, electricityKwh, pricePerKwh, perWatt,
                InstalledPrice.batteryPerKwh(country, currency, table), country));
        return new Result(Status.SHOWN, plane, roofKwp, notes, yield, perWatt, List.copyOf(variants), shade);
    }

    /** The shade on the planes used, or null without a drawn roof; what it takes goes to {@code notes}. */
    private Shading.Result shade(double latitude, List<String> notes) {
        if (drawnRoof == null || chosenPlanes.isEmpty()) return null;
        DrawnScene scene = DrawnScene.of(a);
        if (scene == null) return null;
        List<Shading.Spot> spots = RoofPlanes.spots(scene.ring(), drawnRoof, chosenPlanes, scene.heightM(), latitude, 40);
        if (spots.isEmpty()) return null;
        Shading.Result r = Shading.of(spots, scene.obstacles(), latitude, diffuse, monthlyProduction);
        if (r.main() == null) {
            notes.add("Shade: nothing around shades the panels (" + scene.obstacles().size() + " buildings and trees looked at)");
        } else {
            notes.add("Shade: about " + percent(r.yearLoss()) + " of the year's production lost; most of it from "
                    + r.main().name() + ", " + DrawnScene.whereFrom(r.main()) + ", " + f.length(r.main().top()) + " high");
        }
        return r;
    }

    private static String percent(double share) {
        double p = share * 100;
        return (p < 1 && p > 0 ? "under 1" : String.valueOf(Math.round(p))) + "%";
    }

    private Variant variant(Size size, double wantedKwp, Range roofKwp, Range yield, double electricityKwh,
                            double pricePerKwh, InstalledPrice.PerWatt perWatt, String country) {
        double kWp = Math.max(MIN_KWP, Math.round(wantedKwp * 10) / 10.0);
        boolean limited = kWp > roofKwp.typical();
        if (limited) kWp = Math.floor(roofKwp.typical() * 10) / 10.0;
        Range production = yield.times(kWp);
        Range share = SelfConsumption.share(production.typical() / electricityKwh, 0);
        Range used = share.times(production);
        // What is used cannot be more than the home uses.
        used = new Range(Math.min(used.low(), electricityKwh), Math.min(used.typical(), electricityKwh),
                Math.min(used.high(), electricityKwh));
        Range leftOver = new Range(Math.max(0, production.low() - used.high()), Math.max(0, production.typical() - used.typical()),
                Math.max(0, production.high() - used.low()));
        Range saving = used.times(pricePerKwh);
        Range price = InstalledPrice.rooftopPv(perWatt, kWp);
        double inverter = INVERTER_SHARE * price.typical();
        Range simple = Payback.simple(price, saving);
        Range payback = null;
        if (simple != null) {
            Double lo = years(simple.low(), saving.typical());
            Double typ = years(simple.typical(), saving.typical());
            Double hi = years(simple.high(), saving.typical());
            if (typ != null) payback = new Range(lo == null ? typ : lo, typ, hi == null ? Payback.YEARS : hi);
        }
        double net = Payback.netCash(price.typical(), saving.typical(), Payback.PV_DEGRADATION, INVERTER_YEAR, inverter);
        double co2 = used.typical() * Co2.electricity(country).gPerKwh().typical() / 1000;
        return new Variant(size, kWp, limited, production, used, leftOver, saving, price, simple, payback, net,
                inverter, co2, null);
    }

    /**
     * The larger system with a battery: 1 kWh per kWp for the left-over, larger when the power cuts call for
     * a backup battery ({@link com.weshape.backend.calc.Battery#plan}); a hybrid inverter; the battery and the
     * inverter bought again in year 12.
     */
    private Variant withBattery(Variant base, Range yield, double electricityKwh, double pricePerKwh,
                                InstalledPrice.PerWatt perWatt, InstalledPrice.PerWatt perKwh, String country) {
        double kWp = base.kWp();
        var advice = com.weshape.backend.calc.Battery.plan(true, a.path("independent").asBoolean(false), cuts(), cutLength());
        double forLeftOver = Math.round(BATTERY_KWH_PER_KWP * kWp * 2) / 2.0;
        double forCuts = 0;
        if (advice != com.weshape.backend.calc.Battery.Advice.NONE) {
            Range need = com.weshape.backend.calc.Battery.kwh(advice, cutLength(), Range.exactly(electricityKwh / 365), false);
            forCuts = Math.round(need.typical() * 2) / 2.0;
        }
        double kwh = Math.max(forLeftOver, forCuts);
        Range production = base.productionKwh();
        Range share = SelfConsumption.share(production.typical() / electricityKwh, kwh / kWp);
        Range used = share.times(production);
        used = new Range(Math.min(used.low(), electricityKwh), Math.min(used.typical(), electricityKwh),
                Math.min(used.high(), electricityKwh));
        Range leftOver = new Range(Math.max(0, production.low() - used.high()), Math.max(0, production.typical() - used.typical()),
                Math.max(0, production.high() - used.low()));
        Range saving = used.times(pricePerKwh);
        Range solarPrice = InstalledPrice.rooftopPv(perWatt, kWp).times(1 + HYBRID_EXTRA);
        boolean sameCurrency = perKwh.currency().equals(perWatt.currency());
        Range batteryPrice = perKwh.perWatt().times(kwh);
        Range price = sameCurrency ? solarPrice.plus(batteryPrice) : solarPrice;
        double inverter = INVERTER_SHARE * InstalledPrice.rooftopPv(perWatt, kWp).typical();
        double replace = inverter + (sameCurrency ? batteryPrice.typical() : 0);
        Range simple = Payback.simple(price, saving);
        Range payback = null;
        if (simple != null) {
            double ratio = replace / price.typical();
            Double lo = Payback.years(simple.low() * saving.typical(), saving.typical(), Payback.PV_DEGRADATION, BATTERY_YEAR,
                    ratio * simple.low() * saving.typical());
            Double typ = Payback.years(price.typical(), saving.typical(), Payback.PV_DEGRADATION, BATTERY_YEAR, replace);
            Double hi = Payback.years(simple.high() * saving.typical(), saving.typical(), Payback.PV_DEGRADATION, BATTERY_YEAR,
                    ratio * simple.high() * saving.typical());
            if (typ != null) payback = new Range(lo == null ? typ : lo, typ, hi == null ? Payback.YEARS : hi);
        }
        double net = Payback.netCash(price.typical(), saving.typical(), Payback.PV_DEGRADATION, BATTERY_YEAR, replace);
        double co2 = used.typical() * Co2.electricity(country).gPerKwh().typical() / 1000;
        double usable = kwh * com.weshape.backend.calc.Battery.DEPTH_OF_DISCHARGE;
        Range essential = com.weshape.backend.calc.Battery.ESSENTIAL_KWH_PER_DAY;
        Range hours = new Range(usable / essential.high() * 24, usable / essential.typical() * 24, usable / essential.low() * 24);
        Battery battery = new Battery(kwh, forCuts > forLeftOver, advice, batteryPrice, sameCurrency ? batteryPrice.typical() : 0, hours);
        return new Variant(Size.YEARLY_WITH_BATTERY, kWp, base.roofLimited(), production, used, leftOver, saving, price,
                simple, payback, net, inverter, co2, battery);
    }

    private com.weshape.backend.calc.Battery.Cuts cuts() {
        return switch (text("cuts")) {
            case "hardlyEver" -> com.weshape.backend.calc.Battery.Cuts.HARDLY;
            case "monthly" -> com.weshape.backend.calc.Battery.Cuts.MONTHLY;
            case "mostDays" -> com.weshape.backend.calc.Battery.Cuts.DAILY;
            default -> com.weshape.backend.calc.Battery.Cuts.NEVER;
        };
    }

    private com.weshape.backend.calc.Battery.CutLength cutLength() {
        return switch (text("cutLength")) {
            case "underHour" -> com.weshape.backend.calc.Battery.CutLength.UNDER_HOUR;
            case "overDay" -> com.weshape.backend.calc.Battery.CutLength.OVER_DAY;
            default -> com.weshape.backend.calc.Battery.CutLength.HOURS;
        };
    }

    /** Years to pay back a price of {@code simpleYears} × the saving, with the inverter again in year 12. */
    private static Double years(double simpleYears, double saving) {
        double price = simpleYears * saving;
        return Payback.years(price, saving, Payback.PV_DEGRADATION, INVERTER_YEAR, INVERTER_SHARE * price);
    }

    // ------------------------------------------------------------------ the roof

    SolarPv.Facing facing() {
        return switch (text("facing")) {
            case "north" -> SolarPv.Facing.NORTH;
            case "eastWest" -> SolarPv.Facing.EAST_OR_WEST;
            case "flat" -> SolarPv.Facing.FLAT;
            default -> SolarPv.Facing.SOUTH;
        };
    }

    /**
     * The roof area facing the chosen way, m², less what is kept free; what was taken off goes to
     * {@code notes}. With the roof drawn in the app's 3D step (its outline, shape, pitch and what
     * stands on it), its planes decide the area and the way (Gál Timea, 2026-11-30); otherwise the
     * size buttons and the compass answer.
     */
    double roofPlane(List<String> notes, double latitude) {
        RoofPlanes.Roof drawn = drawnRoof();
        if (drawn != null && drawn.totalM2() > 0) return drawnPlane(drawn, notes, latitude);
        JsonNode size = a.path("sizes").path("roof");
        double roof;
        if (size.path("m2").isNumber() && size.path("m2").asDouble() > 0) {
            roof = size.path("m2").asDouble();
        } else {
            roof = switch (size.path("size").asText("medium")) {
                case "small" -> SMALL_ROOF_M2;
                case "large" -> LARGE_ROOF_M2;
                default -> MEDIUM_ROOF_M2;
            };
        }
        boolean flat = "flat".equals(text("facing")) || "flat".equals(text("roofShape"));
        boolean hip = "hip".equals(text("roofShape"));
        boolean eastWest = "eastWest".equals(text("facing"));
        // Two planes face the chosen way on a flat roof and an east–west gable; one otherwise.
        boolean twoPlanes = flat || (eastWest && !hip);
        double share = flat || (eastWest && !hip) ? 1.0 : hip ? 1.0 / 3 : 0.5;
        double plane = roof * share;
        String which = flat ? "the whole flat roof" : twoPlanes ? "both halves (east and west)"
                : hip ? "the third facing that way" : "the half facing that way";
        notes.add("Roof about " + f.area(roof) + ": " + which + ", about " + f.area(plane));
        return keptFree(plane, twoPlanes, false, notes);
    }

    /** The planes of the roof drawn, or null when the app gave none (a block of flats, an older assessment). */
    RoofPlanes.Roof drawnRoof() {
        if (a.path("noPlot").asBoolean(false)) return null;
        JsonNode main = null;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false)) main = b;
        }
        if (main == null || !main.path("outline").isArray() || main.path("outline").size() < 3) return null;
        List<double[]> lonLat = new ArrayList<>();
        for (JsonNode p : main.path("outline")) {
            if (p.isArray() && p.size() >= 2) lonLat.add(new double[]{p.get(0).asDouble(), p.get(1).asDouble()});
        }
        if (lonLat.size() < 3) return null;
        String shape = text("roofShape");
        if (shape.isEmpty()) {
            shape = switch (main.path("roofShape").asText("")) {
                case "flat" -> "flat";
                case "hipped", "pyramidal", "half_hipped", "mansard" -> "hip";
                default -> "gable";
            };
        }
        // What stands on the roof belongs to this building only when it was drawn on it.
        List<RoofPlanes.Thing> things = new ArrayList<>();
        if (main.path("id").asText("").equals(a.path("homeFor").asText(null))) {
            for (JsonNode t : a.path("roofThings")) {
                things.add(new RoofPlanes.Thing(t.path("kind").asText("other"), t.path("x").asDouble(), t.path("y").asDouble()));
            }
        }
        return RoofPlanes.of(RoofPlanes.metres(lonLat), shape, RoofPlanes.pitchDeg(text("roofPitch")), things);
    }

    /**
     * The planes of the drawn roof facing the best way: grouped by the way they face (an
     * east–west gable gives two planes facing east or west), the group making the most in a
     * year is used. A roof area the person typed scales the drawn planes.
     */
    private double drawnPlane(RoofPlanes.Roof roof, List<String> notes, double latitude) {
        double scale = 1;
        JsonNode typed = a.path("sizes").path("roof").path("m2");
        if (typed.isNumber() && typed.asDouble() > 0) scale = typed.asDouble() / roof.totalM2();
        java.util.Map<SolarPv.Facing, Double> groups = new java.util.LinkedHashMap<>();
        java.util.Map<SolarPv.Facing, Integer> counts = new java.util.LinkedHashMap<>();
        for (RoofPlanes.Plane p : roof.planes()) {
            SolarPv.Facing way = RoofPlanes.facing(p);
            groups.merge(way, p.areaM2() * scale, Double::sum);
            counts.merge(way, 1, Integer::sum);
        }
        SolarPv.Facing best = null;
        double bestEnergy = -1;
        for (var e : groups.entrySet()) {
            double energy = e.getValue() * SolarPv.orientationFactor(e.getKey(), latitude).typical();
            if (energy > bestEnergy) {
                bestEnergy = energy;
                best = e.getKey();
            }
        }
        chosen = best;
        drawnRoof = roof;
        for (int i = 0; i < roof.planes().size(); i++) {
            if (RoofPlanes.facing(roof.planes().get(i)) == best) chosenPlanes.add(i);
        }
        double plane = groups.get(best);
        int things = roof.planes().stream().mapToInt(RoofPlanes.Plane::things).sum();
        String shape = switch (roof.shape()) {
            case "flat" -> "flat";
            case "hip" -> "hipped";
            default -> "gabled";
        };
        notes.add("Roof drawn in the app: " + shape + (roof.shape().equals("flat") ? "" : ", " + Math.round(roof.pitchDeg()) + "°")
                + " over " + f.area(roof.footprintM2()) + " of plan, about " + f.area(roof.totalM2() * scale)
                + (scale != 1 ? " (scaled to the roof area given)" : ""));
        notes.add((counts.get(best) > 1 ? "The " + counts.get(best) + " planes facing " : "The plane facing ")
                + wayName(best) + ": about " + f.area(plane)
                + (things > 0 ? ", less what stands on the roof (" + things + ")" : ""));
        return keptFree(plane, counts.get(best) > 1, things > 0, notes);
    }

    private static String wayName(SolarPv.Facing way) {
        return switch (way) {
            case SOUTH -> "south";
            case SOUTH_EAST_OR_WEST -> "south-east or south-west";
            case EAST_OR_WEST, EAST_WEST_FLAT_PAIR -> "east or west";
            case NORTH_EAST_OR_WEST -> "north-east or north-west";
            case NORTH -> "north";
            case FLAT -> "the sky (flat)";
        };
    }

    /**
     * What the person keeps free on the roof (the step before): a part not wanted takes the good
     * side (or one of the two); a chimney or a window with its margin, unless the roof drawn in the
     * app already holds what stands on it.
     */
    private double keptFree(double plane, boolean twoPlanes, boolean thingsDrawn, List<String> notes) {
        if (!a.path("excludeSomewhere").asBoolean(false)) return plane;
        Set<String> zones = texts(a, "zones");
        JsonNode keeps = a.path("keeps");
        int lostHalves = 0;
        for (String z : zones) {
            if (!z.startsWith("roof")) continue;
            Set<String> whys = texts(keeps.path(z), "whys");
            boolean whole = whys.contains("notWanted") || whys.contains("hardToReach") || whys.contains("rules");
            String part = zoneName(z);
            if (whole) {
                if (z.equals("roofWhole") || !twoPlanes) {
                    notes.add(part + " kept free: taken to be the side facing the sun, so nothing goes on the roof");
                    return 0;
                }
                lostHalves++;
                notes.add(part + " kept free: taken to be one of the two good sides");
                continue;
            }
            if (thingsDrawn) continue;
            if (whys.contains("chimney")) {
                plane -= KeptFree.CHIMNEY_M2.typical();
                notes.add("A chimney (" + part.toLowerCase() + "): " + f.area(KeptFree.CHIMNEY_M2.typical())
                        + " left out with room around it");
            }
            JsonNode k = keeps.path(z);
            if (whys.contains("window") && k.path("windowW").isNumber() && k.path("windowH").isNumber()) {
                double w = k.path("windowW").asDouble() + 2 * KeptFree.MARGIN_M;
                double h = k.path("windowH").asDouble() + 2 * KeptFree.MARGIN_M;
                plane -= w * h;
                notes.add("A window (" + part.toLowerCase() + "): " + f.area(w * h) + " left out with "
                        + f.length(KeptFree.MARGIN_M) + " around it");
            }
        }
        if (lostHalves > 0) plane *= Math.max(0, 1 - 0.5 * lostHalves);
        return Math.max(0, plane);
    }

    private static String zoneName(String z) {
        return switch (z) {
            case "roofFront" -> "The front of the roof";
            case "roofBack" -> "The back of the roof";
            case "roofLeft" -> "The left side of the roof";
            case "roofRight" -> "The right side of the roof";
            default -> "The whole roof";
        };
    }

    // ------------------------------------------------------------------ reading

    private String text(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : "";
    }

    private static Set<String> texts(JsonNode node, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = node == null ? null : node.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
