package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.KeptFree;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.SolarPv;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rooftop solar for the home, in two sizes, decided with Timi on 2026-11-22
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
 *   <li>Installed price from the expert's bands ({@link InstalledPrice}); the inverter again in year 12
 *       at {@link #INVERTER_SHARE} of the price; the price of electricity +3% a year; the panels −0.5% a year.</li>
 *   <li>Upkeep is not counted in money; the report says what it needs.</li>
 * </ul>
 */
public final class RooftopSolar {

    /** The inverter bought again in this year [expert input, section 11: inverter life 12 years]. */
    public static final int INVERTER_YEAR = 12;
    /** Its price as a share of the system's [Judgement, WeShape, decided with Timi]. */
    public static final double INVERTER_SHARE = 0.15;
    /** The daytime size makes this share of the year's electricity [Decided with Timi]. */
    public static final double DAYTIME_RATIO = 1.0 / 3;
    /** Smaller than this does not make a rooftop system [Judgement, WeShape: two or three panels]. */
    public static final double MIN_KWP = 0.8;
    /** Roof sizes on the app's buttons, m². */
    static final double SMALL_ROOF_M2 = 30, MEDIUM_ROOF_M2 = 60, LARGE_ROOF_M2 = 100;

    public enum Status { SHOWN, NO_ROOF, ROOF_KEPT_FREE, ROOF_TOO_SMALL, NOT_OWNER, NO_ELECTRICITY, NO_SOLAR_DATA }

    public enum Size { DAYTIME, YEARLY }

    /**
     * One size.
     *
     * @param roofLimited  smaller than wanted because the roof is not larger
     * @param paybackYears null when it does not pay back within 20 years
     */
    public record Variant(Size size, double kWp, boolean roofLimited, Range productionKwh, Range usedKwh,
                          Range leftOverKwh, Range savingFirstYear, Range price, Range simplePayback,
                          Range paybackYears, double netCash20, double inverterCost, double co2SavedKg) {
    }

    /**
     * @param roofPlaneM2  the roof area facing the chosen way, after what was taken off
     * @param roofNotes    what was taken off, for the report
     * @param yieldPerKwp  kWh per kWp a year on this roof
     */
    public record Result(Status status, double roofPlaneM2, Range roofKwp, List<String> roofNotes, Range yieldPerKwp,
                         InstalledPrice.PerWatt perWatt, List<Variant> variants) {
    }

    private final JsonNode a;
    private final ReportFormat f;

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
        return new RooftopSolar(answers, format).run(country, currency, latitude, electricityKwh, pricePerKwh, pvout, table);
    }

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
        double plane = roofPlane(notes);
        if (plane <= 0) {
            return new Result(Status.ROOF_KEPT_FREE, 0, null, notes, null, perWatt, List.of());
        }
        Range roofKwp = SolarPv.kWpOnRoof(plane);
        Range yield = SolarPv.orientationFactor(facing(), latitude).times(pvout);
        if (roofKwp.typical() < MIN_KWP) {
            return new Result(Status.ROOF_TOO_SMALL, plane, roofKwp, notes, yield, perWatt, List.of());
        }
        List<Variant> variants = new ArrayList<>();
        Variant daytime = variant(Size.DAYTIME, DAYTIME_RATIO * electricityKwh / yield.typical(), roofKwp, yield,
                electricityKwh, pricePerKwh, perWatt, country);
        variants.add(daytime);
        Variant yearly = variant(Size.YEARLY, electricityKwh / yield.typical(), roofKwp, yield, electricityKwh,
                pricePerKwh, perWatt, country);
        // When the roof stops both at the same size, there is one size only.
        if (yearly.kWp() > daytime.kWp() + 0.05) variants.add(yearly);
        return new Result(Status.SHOWN, plane, roofKwp, notes, yield, perWatt, List.copyOf(variants));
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
                inverter, co2);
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

    /** The roof area facing the chosen way, m², less what is kept free; what was taken off goes to {@code notes}. */
    double roofPlane(List<String> notes) {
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
