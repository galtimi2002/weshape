package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Boiler;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.DistrictHeat;
import com.weshape.backend.calc.Firewood;
import com.weshape.backend.calc.FlatPosition;
import com.weshape.backend.calc.GasBill;
import com.weshape.backend.calc.GasBottle;
import com.weshape.backend.calc.GeneratorFuel;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.calc.Pellets;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.YearFromMonths;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What the home uses and pays today, source by source, a year (page 2 of the report: "Energy
 * baseline"). Decided with Gál Timea, 2026-11-21: docs/decisions/2026-11-21-baseline-today.md.
 *
 * <ul>
 *   <li>The price is the person's own: paid ÷ energy, from the same bills.</li>
 *   <li>Three months become a year by their season and the place's climate ({@link YearFromMonths});
 *       without the climate, three months × 4 and the flag {@link #NO_CLIMATE}.</li>
 *   <li>Gas heats when the home is heated and hot water when hot water is used [Judgement, WeShape:
 *       the questions do not say which source does which]; summer bills leave the heating to the
 *       building ({@link HeatDemand}, through a gas boiler {@link Boiler.Kind#GAS_CONDENSING}).</li>
 *   <li>Firewood and pellets: the amount of a heating season (a year) × the price the person gave.</li>
 *   <li>Bottled gas: a winter month's and a summer month's count; the months between by the place's
 *       heating need, the coldest month getting the winter count.</li>
 *   <li>District heat: the monthly payment and heat, for the whole year or only the heating season (the
 *       months whose heating need is at least {@link #HEATING_MONTH_SHARE} of the coldest month's).</li>
 * </ul>
 * Amounts in kWh are ranges where the conversion is uncertain (gas per m³, firewood, bottles); the cost
 * is what the bills say, so it is one figure. CO₂: electricity by country (Ember), fuels by kind
 * (IPCC), as in {@link Co2}; district heat a general range until there is a country table
 * ({@link #DISTRICT_HEAT_G_PER_KWH}, {@link #DISTRICT_CO2_ESTIMATE}).
 */
public final class Baseline {

    /** [GENERATOR]: its fuel; amount in litres, kWh the electricity it gives out (KAN-216, Gál Timea, 2026-12-19). */
    public enum Energy { ELECTRICITY, GAS, DISTRICT_HEAT, FIREWOOD, PELLETS, GAS_BOTTLES, GENERATOR }

    /** The climate of the place was not known: three months were taken × 4. */
    public static final String NO_CLIMATE = "NO_CLIMATE";
    /** The gas bills were from months without heating: the heating is worked out from the building. */
    public static final String HEATING_FROM_BUILDING = "HEATING_FROM_BUILDING";
    /** District heat is not on the bill: its energy is not known. */
    public static final String DISTRICT_HEAT_UNKNOWN = "DISTRICT_HEAT_UNKNOWN";
    /** District heat's CO₂ is a general estimate, not the country's own. */
    public static final String DISTRICT_CO2_ESTIMATE = "DISTRICT_CO2_ESTIMATE";

    /**
     * g CO₂e per kWh of district heat, until there is a country table (decided with Gál Timea,
     * 2026-11-21): typical as heat from natural gas, low towards biomass, high towards coal. Per fuel,
     * at 85% generation efficiency, 2021: natural gas 236–242, hard coal 393–407, biomass 5–8 g/kWh
     * [VDA, Emission factors 2025, from IEA data]. Low end [Judgement, WeShape: mostly biomass with
     * some gas].
     */
    public static final Range DISTRICT_HEAT_G_PER_KWH = new Range(50, 240, 420);
    /** A generator is used, but its fuel is not asked: it is not counted. */
    public static final String GENERATOR_NOT_COUNTED = "GENERATOR_NOT_COUNTED";
    /** The generator's fuel was not known (or not asked yet): petrol was assumed (Gál Timea, 2026-12-19). */
    public static final String GENERATOR_FUEL_ASSUMED = "GENERATOR_FUEL_ASSUMED";

    /** A heating month needs at least this share of the coldest month's heating [Judgement, WeShape]. */
    static final double HEATING_MONTH_SHARE = 0.20;
    /** Heating months when the climate is not known [Judgement, WeShape: October to April]. */
    static final int HEATING_MONTHS_UNKNOWN = 7;

    /** Heating degree days a year, from which a zone of the expert's method is reached [Judgement, WeShape]. */
    static final double COLD_FROM_HDD = 3500;
    static final double COOL_FROM_HDD = 1800;
    static final double MILD_FROM_HDD = 600;

    /**
     * One energy source a year.
     *
     * @param amountYear  in the unit the person gave (kWh, m³, stacked m³, bags, bottles ...)
     * @param amountUnit  that unit, as the app names it
     * @param kwhYear     the energy, kWh; null when not known
     * @param costYear    what it costs a year, in the bills' currency
     * @param pricePerKwh the person's own price; null when the energy is not known
     * @param co2Kg       kg CO₂e a year; null when not known
     */
    public record Line(Energy energy, double amountYear, String amountUnit, Range kwhYear, double costYear,
                       Double pricePerKwh, Range co2Kg) {
    }

    public record Result(List<Line> lines, double costYear, Range kwhYear, Range co2Kg, Set<String> flags) {
    }

    private final JsonNode a;
    private final String country;
    private final double[] hdd;
    private final double[] cdd;
    private final Set<String> flags = new LinkedHashSet<>();

    private Baseline(JsonNode answers, String country, double[] monthlyMeanC) {
        this.a = answers;
        this.country = country;
        this.hdd = monthlyMeanC == null ? null : DegreeDays.heating(monthlyMeanC);
        this.cdd = monthlyMeanC == null ? null : DegreeDays.cooling(monthlyMeanC);
    }

    /**
     * @param answers      the checked answers of a finished assessment ({@code AnswersCheck})
     * @param country      ISO 3166-1 alpha-2
     * @param monthlyMeanC the place's average temperature of each month, January first; null if not known
     */
    public static Result of(JsonNode answers, String country, double[] monthlyMeanC) {
        return new Baseline(answers, country, monthlyMeanC).run();
    }

    private Result run() {
        Set<String> sources = texts("sources");
        List<Line> lines = new ArrayList<>();
        if (sources.contains("mains")) lines.add(electricity());
        if (sources.contains("pipedGas")) lines.add(gas());
        if (sources.contains("district")) lines.add(district());
        if (sources.contains("wood") && num("firewoodAmount") > 0) lines.add(firewood());
        if (sources.contains("pellets") && num("pelletsAmount") > 0) lines.add(pellets());
        if (sources.contains("gasBottles")) lines.add(bottles());
        // The generator's fuel: what is spent on it a month (Gál Timea, 2026-12-04); with the price of a
        // litre, the litres it burns, and from them the electricity it gives out (KAN-216, 2026-12-19).
        if (sources.contains("generator")) {
            if (has("generatorFuelPerMonth")) {
                double costYear = num("generatorFuelPerMonth") * 12;
                Double perLitre = generatorFuelPerLitre();
                lines.add(perLitre == null
                        ? new Line(Energy.GENERATOR, 12, "month", null, costYear, null, null)
                        : generator(costYear, costYear / perLitre));
            } else {
                flags.add(GENERATOR_NOT_COUNTED);
            }
        }

        double cost = 0;
        Range kwh = Range.exactly(0);
        Range co2 = Range.exactly(0);
        for (Line l : lines) {
            cost += l.costYear();
            if (l.kwhYear() != null) kwh = kwh.plus(l.kwhYear());
            if (l.co2Kg() != null) co2 = co2.plus(l.co2Kg());
        }
        return new Result(List.copyOf(lines), cost, kwh, co2, Set.copyOf(flags));
    }

    // ------------------------------------------------------------------ sources

    /**
     * The generator a year: litres × the electricity a litre gives (a range, {@link GeneratorFuel}); the
     * price per kWh of that electricity; CO₂ from the fuel burnt (its energy, not the electricity's).
     */
    private Line generator(double costYear, double litres) {
        GeneratorFuel.Kind kind = GeneratorFuel.of(text("generatorFuelType", ""));
        if (kind == null) {
            kind = GeneratorFuel.Kind.PETROL;
            flags.add(GENERATOR_FUEL_ASSUMED);
        }
        Range kwh = GeneratorFuel.electricKwhPerLitre(kind).times(litres);
        Range co2 = Co2.kg(Range.exactly(litres * GeneratorFuel.fuelKwhPerLitre(kind)),
                Co2.perKwh(GeneratorFuel.co2Fuel(kind)));
        return new Line(Energy.GENERATOR, litres, "litre", kwh, costYear,
                kwh.typical() > 0 ? costYear / kwh.typical() : null, co2);
    }

    /** What the generator runs on; null when not known (petrol is then used). */
    public static GeneratorFuel.Kind generatorKind(JsonNode answers) {
        JsonNode n = answers.get("generatorFuelType");
        return GeneratorFuel.of(n == null ? "" : n.asText());
    }

    /** Whether a generator's electricity is counted (its litres were known). */
    public static boolean generatorCounted(Result r) {
        return r.lines().stream().anyMatch(l -> l.energy() == Energy.GENERATOR && l.kwhYear() != null);
    }

    /** The electricity the home uses a year, from the mains and from its generator: kWh and the price of a kWh. */
    public record HomeElectricity(double kwh, Double pricePerKwh) {
    }

    /**
     * Mains and generator electricity together (Gál Timea, 2026-12-19: the generator's counts in what
     * solar and the other options could replace); the price is the average of the two by their kWh.
     */
    public static HomeElectricity homeElectricity(Result r) {
        double kwh = 0, cost = 0;
        boolean priced = false;
        for (Line l : r.lines()) {
            double k;
            if (l.energy() == Energy.ELECTRICITY) k = l.amountYear();
            else if (l.energy() == Energy.GENERATOR && l.kwhYear() != null) k = l.kwhYear().typical();
            else continue;
            kwh += k;
            if (l.pricePerKwh() != null) {
                cost += k * l.pricePerKwh();
                priced = true;
            }
        }
        return new HomeElectricity(kwh, priced && kwh > 0 ? cost / kwh : null);
    }

    private Line electricity() {
        double kwh;
        double cost;
        if (bool("useYear")) {
            kwh = num("electricityYearKwh");
            cost = num("paidYear");
        } else if (bool("useAverage")) {
            kwh = num("electricityAverageKwh") * 12;
            cost = num("paidAverage") * 12;
        } else {
            double[] use = three("electricityKwh");
            double[] paid = three("paid");
            int[] months = months();
            kwh = hdd == null ? noClimate(sum(use)) : YearFromMonths.electricity(use, months, hdd, cdd);
            cost = sum(use) > 0 ? kwh * sum(paid) / sum(use) : sum(paid) / months.length * 12;
        }
        Range energy = Range.exactly(kwh);
        Range co2 = Co2.kg(energy, Co2.electricity(country).gPerKwh());
        return new Line(Energy.ELECTRICITY, kwh, "kWh", energy, cost, kwh > 0 ? cost / kwh : null, co2);
    }

    private Line gas() {
        GasBill.Unit unit = GasBill.Unit.valueOf(text("gasUnit", "m3").toUpperCase(Locale.ROOT));
        Set<String> uses = texts("uses");
        // What the gas does, as the person said it (Powers); before that was asked, from what they want.
        boolean known = Powers.known(a);
        boolean heating = known ? Powers.of(a, "heating").contains("pipedGas") : uses.contains("heating");
        boolean hotWater = known ? Powers.of(a, "hotWater").contains("pipedGas") || Powers.of(a, "pool").contains("pipedGas")
                : uses.contains("hotWater");
        double amountYear;
        double cost;
        if (bool("gasUseYear")) {
            amountYear = num("gasYearAmount");
            cost = num("gasYearPaid");
        } else {
            double[] amounts = three("gasAmount");
            double[] paid = three("gasPaid");
            double pricePerUnit = sum(amounts) > 0 ? sum(paid) / sum(amounts) : 0;
            if (hdd == null) {
                amountYear = noClimate(sum(amounts));
            } else {
                // Gas for neither heating nor hot water (cooking) is the same every month.
                YearFromMonths.Gas g = YearFromMonths.gas(amounts, months(), hdd, heating, hotWater || !heating);
                amountYear = g.year();
                if (!g.heatingSeen() && heating) {
                    // The heating, from the building, in the bill's unit at the person's own price.
                    flags.add(HEATING_FROM_BUILDING);
                    double perUnitKwh = GasBill.kwh(1, unit, country).typical();
                    amountYear += buildingHeatingGasKwh() / perUnitKwh;
                }
            }
            cost = amountYear * pricePerUnit;
        }
        Range kwh = GasBill.kwh(amountYear, unit, country);
        Range co2 = Co2.kg(kwh, Co2.perKwh(Co2.Fuel.NATURAL_GAS));
        return new Line(Energy.GAS, amountYear, unit.name().toLowerCase(Locale.ROOT), kwh, cost,
                kwh.typical() > 0 ? cost / kwh.typical() : null, co2);
    }

    private Line district() {
        int months = bool("districtWholeYear", true) ? 12 : heatingMonths();
        double cost = num("districtPerMonth") * months;
        if (bool("districtNotOnBill")) {
            flags.add(DISTRICT_HEAT_UNKNOWN);
            return new Line(Energy.DISTRICT_HEAT, 0, "", null, cost, null, null);
        }
        DistrictHeat.Unit unit = DistrictHeat.Unit.valueOf(text("districtUnit", "kwh").toUpperCase(Locale.ROOT));
        double amount = num("districtHeatAmount") * months;
        double kwh = DistrictHeat.kwh(amount, unit);
        flags.add(DISTRICT_CO2_ESTIMATE);
        return new Line(Energy.DISTRICT_HEAT, amount, unit.name().toLowerCase(Locale.ROOT), Range.exactly(kwh), cost,
                kwh > 0 ? cost / kwh : null, Co2.kg(Range.exactly(kwh), DISTRICT_HEAT_G_PER_KWH));
    }

    private Line firewood() {
        double amount = num("firewoodAmount");
        Firewood.Unit unit = Firewood.Unit.valueOf(text("firewoodUnit", "stacked").toUpperCase(Locale.ROOT));
        Firewood.Kind kind = Firewood.Kind.valueOf(text("firewoodKind", "unknown").toUpperCase(Locale.ROOT));
        Range kwh = Firewood.energyKwh(amount, unit, kind);
        double cost = amount * num("firewoodPrice");
        return new Line(Energy.FIREWOOD, amount, unit.name().toLowerCase(Locale.ROOT), kwh, cost,
                cost / kwh.typical(), Co2.kg(kwh, Co2.perKwh(Co2.Fuel.FIREWOOD)));
    }

    private Line pellets() {
        double amount = num("pelletsAmount");
        Pellets.Unit unit = switch (text("pelletsUnit", "bag")) {
            case "kg" -> Pellets.Unit.KG;
            case "tonne" -> Pellets.Unit.TONNE;
            case "shortTon" -> Pellets.Unit.SHORT_TON;
            default -> Pellets.Unit.BAG;
        };
        double bagKg = has("pelletBagKg") ? num("pelletBagKg") : us() ? Pellets.US_BAG_KG : Pellets.EU_BAG_KG;
        Range kwh = Range.exactly(Pellets.kwh(amount, unit, bagKg));
        double cost = amount * num("pelletsPrice");
        return new Line(Energy.PELLETS, amount, text("pelletsUnit", "bag"), kwh, cost,
                kwh.typical() > 0 ? cost / kwh.typical() : null, Co2.kg(kwh, Co2.perKwh(Co2.Fuel.PELLETS)));
    }

    private Line bottles() {
        // Saved before winter and summer were asked: one count for every month.
        double winter = has("gasBottlesWinter") ? num("gasBottlesWinter") : num("gasBottlesPerMonth");
        double summer = has("gasBottlesSummer") ? num("gasBottlesSummer") : num("gasBottlesPerMonth");
        double count = bottlesAYear(winter, summer, hdd);
        if (hdd == null) flags.add(NO_CLIMATE);
        GasBottle.Unit unit = switch (text("bottleUnit", us() ? "lb" : "kg")) {
            case "litre" -> "gas".equals(text("bottleLitres", "bottle")) ? GasBottle.Unit.LITRE_LIQUID : GasBottle.Unit.LITRE;
            case "gallon" -> GasBottle.Unit.GALLON;
            case "lb" -> GasBottle.Unit.LB;
            default -> GasBottle.Unit.KG;
        };
        Range kwh = GasBottle.kwhPerBottle(num("bottleSize"), unit).times(count);
        double cost = count * num("bottlePrice");
        return new Line(Energy.GAS_BOTTLES, count, "bottle", kwh, cost,
                kwh.typical() > 0 ? cost / kwh.typical() : null, Co2.kg(kwh, Co2.perKwh(Co2.Fuel.LPG)));
    }

    // ------------------------------------------------------------------ the climate's part

    /**
     * Bottles a year: a summer month's count every month, and the difference to a winter month's
     * spread by the heating need, the coldest month getting all of it. Without a heating season (or
     * a known climate), half the year each.
     */
    static double bottlesAYear(double winter, double summer, double[] hdd) {
        if (hdd == null || DegreeDays.sum(hdd) < 100) return 6 * winter + 6 * summer;
        double max = 0;
        for (double v : hdd) max = Math.max(max, v);
        return Math.max(0, 12 * summer + (winter - summer) * DegreeDays.sum(hdd) / max);
    }

    /** Months whose heating need is at least a fifth of the coldest month's. */
    int heatingMonths() {
        if (hdd == null) {
            flags.add(NO_CLIMATE);
            return HEATING_MONTHS_UNKNOWN;
        }
        return heatingMonths(hdd);
    }

    static int heatingMonths(double[] hdd) {
        double max = 0;
        for (double v : hdd) max = Math.max(max, v);
        if (DegreeDays.sum(hdd) < 100) return 0;
        int n = 0;
        for (double v : hdd) if (v >= HEATING_MONTH_SHARE * max) n++;
        return n;
    }

    /** The heating of the building a year as gas, kWh (the expert's method, through a gas boiler). */
    private double buildingHeatingGasKwh() {
        double area = num("area");
        HeatDemand.Era era = switch (text("era", "unknown")) {
            case "before1960" -> HeatDemand.Era.BEFORE_1960;
            case "from1960" -> HeatDemand.Era.FROM_1960;
            case "from1990" -> HeatDemand.Era.FROM_1990;
            case "from2010" -> HeatDemand.Era.FROM_2010;
            default -> HeatDemand.Era.UNKNOWN;
        };
        HeatDemand.Windows windows = switch (text("windows", "unknown")) {
            case "single" -> HeatDemand.Windows.SINGLE;
            case "doubleOld" -> HeatDemand.Windows.DOUBLE_OLD;
            case "doubleNew" -> HeatDemand.Windows.DOUBLE_NEW;
            case "triple" -> HeatDemand.Windows.TRIPLE;
            case "mix" -> HeatDemand.Windows.MIX;
            default -> HeatDemand.Windows.UNKNOWN;
        };
        if (!(area > 0)) return 0;
        // The floor over an unheated basement loses less than one on the ground; a heated basement or attic adds
        // its m², weighted by what it loses (KAN-215, Gál Timea, 2026-12-19, from the engineer's answers).
        double floor = HeatDemand.floorFactor(era, WantedHeat.floor(a));
        WantedHeat.Parts parts = WantedHeat.parts(a);
        double weighted = parts == null ? area * floor : parts.weightNow(floor);
        if (!(weighted > 0)) return 0;
        Range heat = HeatDemand.annualKwh(weighted, era, windows, zone(DegreeDays.sum(hdd))).times(flatFactor());
        return Boiler.fuelKwh(heat, Boiler.Kind.GAS_CONDENSING).typical();
    }

    /**
     * A flat in a block, as drawn in the app (Gál Timea, 2026-11-30): the share of a house's heating it
     * needs by where it is ({@link FlatPosition}); 1 for a house, or a flat not drawn.
     */
    /** [flatFactor] of the answers, for tests. */
    static double factorForTest(JsonNode answers, String country, double[] hdd) {
        return new Baseline(answers, country, hdd).flatFactor();
    }

    double flatFactor() {
        if (!a.path("noPlot").asBoolean(false)) return 1;
        JsonNode f = a.path("flatSpot");
        double length = f.path("widthM").asDouble(0), depth = f.path("depthM").asDouble(0);
        if (!(length > 0) || !(depth > 0)) return 1;
        int level = f.path("level").asInt(0);
        int floors = 0;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false)) floors = b.path("floors").asInt(0);
        }
        double windowsM2 = 0;
        boolean corner = f.has("end");
        int windowCount = 0;
        for (JsonNode w : f.path("windows")) {
            windowsM2 += w.path("w").asDouble(0) * w.path("h").asDouble(0);
            windowCount++;
            if (w.path("corner").asDouble(0) == 1) corner = true;
        }
        for (JsonNode b : a.path("balconies")) {
            if (b.path("corner").asBoolean(false)) corner = true;
        }
        // The real floor area from the contract, when given (KAN-346).
        double floorM2 = a.path("flatFloorAreaUnknown").asBoolean(false) ? Double.NaN
                : a.path("flatFloorAreaM2").asDouble(Double.NaN);
        return FlatPosition.factor(length, depth, corner, floors > 0 && level >= floors, level == 1,
                windowCount > 0 ? windowsM2 : Double.NaN, floorM2);
    }

    /** The expert's climate zone from the heating degree days of a year. */
    static HeatDemand.Zone zone(double hddYear) {
        if (hddYear >= COLD_FROM_HDD) return HeatDemand.Zone.COLD;
        if (hddYear >= COOL_FROM_HDD) return HeatDemand.Zone.COOL_TEMPERATE;
        if (hddYear >= MILD_FROM_HDD) return HeatDemand.Zone.MILD;
        return HeatDemand.Zone.HOT_HUMID;
    }

    // ------------------------------------------------------------------ reading the answers

    private double noClimate(double threeMonths) {
        flags.add(NO_CLIMATE);
        return threeMonths * 4;
    }

    /** US units: the app's defaults are a 40 lb bag of pellets and bottles in lb. */
    private boolean us() {
        return "us".equals(text("unitSystem", "metric"));
    }

    private int[] months() {
        JsonNode m = a.get("months");
        if (m == null || !m.isArray() || m.size() != 3) return new int[] {0, 1, 2};
        return new int[] {m.get(0).asInt(), m.get(1).asInt(), m.get(2).asInt()};
    }

    private double[] three(String field) {
        JsonNode n = a.get(field);
        return new double[] {n.get(0).asDouble(), n.get(1).asDouble(), n.get(2).asDouble()};
    }

    private boolean has(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isNumber();
    }

    private double num(String field) {
        JsonNode n = a.get(field);
        return n != null && n.isNumber() ? n.asDouble() : 0;
    }

    private boolean bool(String field) {
        return bool(field, false);
    }

    private boolean bool(String field, boolean otherwise) {
        JsonNode n = a.get(field);
        return n != null && n.isBoolean() ? n.asBoolean() : otherwise;
    }

    private String text(String field, String otherwise) {
        JsonNode n = a.get(field);
        return n != null && n.isTextual() ? n.asText() : otherwise;
    }

    private Set<String> texts(String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }

    private static double sum(double[] values) {
        double s = 0;
        for (double v : values) s += v;
        return s;
    }

    /** What a litre of the generator's fuel costs, from the price given per litre or per US gallon. */
    private Double generatorFuelPerLitre() {
        if (!has("generatorFuelPrice") || !(num("generatorFuelPrice") > 0)) return null;
        JsonNode unit = a.get("generatorFuelPriceUnit");
        boolean gallon = unit != null && "gallon".equals(unit.asText());
        return gallon ? num("generatorFuelPrice") / LITRES_PER_GALLON : num("generatorFuelPrice");
    }

    /** A US gallon. */
    static final double LITRES_PER_GALLON = 3.785411784;

}
