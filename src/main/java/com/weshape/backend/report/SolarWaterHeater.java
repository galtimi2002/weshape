package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Boiler;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A solar water heater, decided with Gál Timea on 2026-11-22 (docs/decisions/2026-11-22-solar-water-heater.md):
 *
 * <ul>
 *   <li>hot water: {@link #KWH_PER_PERSON} kWh of heat a person a year (expert, 40 L a day at 60 °C);</li>
 *   <li>the collector covers about 60% in central Europe (expert), more where the sun is stronger: 60% ×
 *       the place's PVGIS yield ÷ {@link #CENTRAL_EUROPE_PVOUT}, at most {@link #MAX_COVER} [Judgement, WeShape];</li>
 *   <li>it saves what heats the water now, taken in this order: piped gas, district heat, bottled gas,
 *       electricity, firewood, pellets, at the person's own price per kWh and the heater's efficiency;</li>
 *   <li>1–1.5 m² of collector a person (expert); on the roof or in the garden; owners only;</li>
 *   <li>equipment price: a 200 L set with collectors and tank in shops, €400–1,500 (E8; low end
 *       [Judgement]), for 4 people, the same for every country; no installation (2026-11-22-equipment-prices.md);
 *       for another number of people half the price is fixed, half follows the size [Judgement];</li>
 *   <li>lasts about 20 years (expert): nothing replaced; the price of energy +3% a year.</li>
 * </ul>
 */
public final class SolarWaterHeater {

    /** A 200 L set (collectors, tank, fittings) in shops, for {@link #PRICE_PEOPLE} people, € [E8; low end Judgement]. */
    public static final Range EQUIPMENT_EUR = Range.of(400, 1500);

    /** Heat for hot water, kWh a person a year [expert input §2, S2, S7]. */
    public static final double KWH_PER_PERSON = 800;
    /** Share covered in central Europe [expert input §3, S16]. */
    public static final double CENTRAL_EUROPE_COVER = 0.60;
    /** PVGIS kWh per kWp of central Europe (Vienna, Munich about 1,100) [Judgement, WeShape]. */
    public static final double CENTRAL_EUROPE_PVOUT = 1100;
    /** Never more than this, even in the sunniest places [Judgement, WeShape]. */
    public static final double MAX_COVER = 0.85;
    /** Collector area a person, m² [expert input §3: 1–1.5 m² flat plate]. */
    public static final Range M2_PER_PERSON = Range.of(1.0, 1.5);
    /** The expert's price is for this many people (4–6 m²). */
    static final int PRICE_PEOPLE = 4;
    /** Share of the price that does not follow the size [Judgement, WeShape]. */
    static final double FIXED_SHARE = 0.5;
    /** An electric water heater's efficiency, with its standing losses [Judgement, WeShape]. */
    public static final double ELECTRIC_EFFICIENCY = 0.95;

    /** ALREADY_HAS: the person said a solar water heater already heats their water (KAN-349, Gál Timea, 2026-12-20). */
    public enum Status { SHOWN, NO_HOT_WATER, ALREADY_HAS, NO_PEOPLE, NO_PLACE, NOT_OWNER, NOTHING_TO_REPLACE, NO_SOLAR_DATA }

    /**
     * One energy the heater takes from. When the person said several heat the water, each gets an equal
     * share of the heat (half each for two; Gál Timea, 2026-12-20).
     *
     * @param share        of the heat the sun takes over, 0–1
     * @param efficiency   of the heater it relieves
     * @param fuelSavedKwh the fuel (or electricity) not bought any more, kWh a year
     */
    public record Part(Energy energy, double share, double efficiency, double fuelSavedKwh, double pricePerKwh) {
    }

    /**
     * What heats the water now. {@code said}: the person told us (step 6); otherwise the first of gas, district
     * heat, bottles, electricity, wood, pellets they pay for.
     */
    public record Replaced(List<Line> lines, boolean said) {
    }

    /**
     * @param parts        what it saves (the baseline lines it takes from), with equal shares
     * @param said         the person said what heats their water
     * @param fuelSavedKwh the fuel (or electricity) not bought any more, kWh a year, all parts together
     * @param topUp        with ALREADY_HAS: what else the person said heats the water (it covers what the sun cannot)
     */
    public record Result(Status status, int people, double heatKwh, double cover, Range areaM2, List<Part> parts,
                         boolean said, double fuelSavedKwh, List<Energy> topUp, double savingFirstYear, Range price,
                         String currency, InstalledPrice.Basis basis, Range simplePayback, Range paybackYears,
                         double netCash20, double co2SavedKg) {
    }

    private SolarWaterHeater() {
    }

    /** @param pvout PVGIS kWh per kWp at the best tilt at the place; NaN when not known */
    public static Result of(JsonNode a, String country, String currency, Baseline.Result baseline, double pvout,
                            CountryTable table) {
        int people = a.path("people").asInt(0);
        Set<String> uses = texts(a, "uses");
        Set<String> spaces = texts(a, "spaces");
        String ownership = a.path("ownership").asText("");
        if (!uses.contains("hotWater")) return empty(Status.NO_HOT_WATER, people, currency);
        Set<String> powers = Powers.of(a, "hotWater");
        if (powers.contains("solarWater")) {
            return new Result(Status.ALREADY_HAS, people, 0, 0, null, List.of(), true, 0, energies(powers), 0, null,
                    currency, null, null, null, 0, 0);
        }
        if (people <= 0) return empty(Status.NO_PEOPLE, people, currency);
        boolean garden = (spaces.contains("garden") || spaces.contains("notSure"))
                && !"none".equals(a.path("sizes").path("garden").path("size").asText());
        // A flat: its block's roof is not a place (Gál Timea, 2026-12-05).
        boolean roof = !"flat".equals(a.path("type").asText()) && (spaces.contains("roof") || spaces.contains("notSure"));
        if (!roof && !garden && !spaces.contains("land")) {
            return empty(Status.NO_PLACE, people, currency);
        }
        if ("rent".equals(ownership) || "shared".equals(ownership)) return empty(Status.NOT_OWNER, people, currency);
        Optional<Replaced> replaced = replaced(baseline, powers);
        if (replaced.isEmpty()) return empty(Status.NOTHING_TO_REPLACE, people, currency);
        if (!(pvout > 0)) return empty(Status.NO_SOLAR_DATA, people, currency);

        double heat = people * KWH_PER_PERSON;
        double cover = Math.min(MAX_COVER, CENTRAL_EUROPE_COVER * pvout / CENTRAL_EUROPE_PVOUT);
        List<Line> lines = replaced.get().lines();
        double share = 1.0 / lines.size();
        List<Part> parts = new ArrayList<>();
        double fuel = 0, saving = 0, co2 = 0;
        for (Line line : lines) {
            double efficiency = efficiency(line.energy());
            double f = heat * cover * share / efficiency;
            parts.add(new Part(line.energy(), share, efficiency, f, line.pricePerKwh()));
            fuel += f;
            saving += f * line.pricePerKwh();
            co2 += f * gPerKwh(line, country) / 1000;
        }
        Range area = M2_PER_PERSON.times(people);

        CountryTable.Income income = table.income(country);
        Range eur = EQUIPMENT_EUR.times(FIXED_SHARE + (1 - FIXED_SHARE) * people / PRICE_PEOPLE);
        InstalledPrice.Basis basis = InstalledPrice.Basis.REGIONAL;
        Optional<Range> local = InstalledPrice.convert(eur, "EUR", currency, table);
        String inCurrency = local.isPresent() ? currency : "USD";
        Range price = local.orElseGet(() -> InstalledPrice.convert(eur, "EUR", "USD", table).orElse(eur));

        Range savingRange = Range.exactly(saving);
        Range simple = inCurrency.equals(currency) ? Payback.simple(price, savingRange) : null;
        Range payback = null;
        double net = 0;
        if (simple != null) {
            Double lo = Payback.years(simple.low() * saving, saving, 0, 0, 0);
            Double typ = Payback.years(price.typical(), saving, 0, 0, 0);
            Double hi = Payback.years(simple.high() * saving, saving, 0, 0, 0);
            if (typ != null) payback = new Range(lo == null ? typ : lo, typ, hi == null ? Payback.YEARS : hi);
            net = Payback.netCash(price.typical(), saving, 0, 0, 0);
        }
        return new Result(Status.SHOWN, people, heat, cover, area, List.copyOf(parts), replaced.get().said(), fuel,
                List.of(), saving, price, inCurrency, basis, simple, payback, net, co2);
    }

    /** What heats the water now when the person did not say: the first of the order below they pay for. */
    static Optional<Replaced> replaced(Baseline.Result baseline) {
        return replaced(baseline, Set.of());
    }

    /**
     * The energies the hot water is made with now: all the person said heats it (Powers, Gál Timea, 2026-12-04;
     * all of them, in equal shares, 2026-12-20) that are on their bills with a price; else the first of gas,
     * district heat, bottles, electricity, wood, pellets they pay for.
     */
    static Optional<Replaced> replaced(Baseline.Result baseline, Set<String> hotWaterPowers) {
        List<Line> said = new ArrayList<>();
        for (Energy e : energies(hotWaterPowers)) priced(baseline, e).ifPresent(said::add);
        if (!said.isEmpty()) return Optional.of(new Replaced(List.copyOf(said), true));
        for (Energy e : List.of(Energy.GAS, Energy.DISTRICT_HEAT, Energy.GAS_BOTTLES, Energy.ELECTRICITY,
                Energy.FIREWOOD, Energy.PELLETS)) {
            Optional<Line> l = priced(baseline, e);
            if (l.isPresent()) return Optional.of(new Replaced(List.of(l.get()), false));
        }
        return Optional.empty();
    }

    /** The energies behind what the person said heats the water, in their order, each once. */
    static List<Energy> energies(Set<String> hotWaterPowers) {
        List<Energy> out = new ArrayList<>();
        for (String p : hotWaterPowers) {
            Energy e = switch (p) {
                case "mains", "heatPump" -> Energy.ELECTRICITY;
                case "pipedGas" -> Energy.GAS;
                case "gasBottles" -> Energy.GAS_BOTTLES;
                case "wood" -> Energy.FIREWOOD;
                case "pellets" -> Energy.PELLETS;
                case "district" -> Energy.DISTRICT_HEAT;
                default -> null;
            };
            if (e != null && !out.contains(e)) out.add(e);
        }
        return out;
    }

    private static Optional<Line> priced(Baseline.Result baseline, Energy e) {
        return baseline.lines().stream()
                .filter(x -> x.energy() == e && x.pricePerKwh() != null && x.pricePerKwh() > 0).findFirst();
    }

    static double efficiency(Energy e) {
        return switch (e) {
            case GAS, GAS_BOTTLES -> Boiler.Kind.GAS_CONDENSING.efficiency.typical();
            case DISTRICT_HEAT -> 1.0;
            case ELECTRICITY, GENERATOR -> ELECTRIC_EFFICIENCY;
            case FIREWOOD -> Boiler.Kind.LOG_BOILER.efficiency.typical();
            case PELLETS -> Boiler.Kind.PELLET_BOILER.efficiency.typical();
        };
    }

    private static double gPerKwh(Line line, String country) {
        return switch (line.energy()) {
            case GAS -> Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical();
            case GAS_BOTTLES -> Co2.perKwh(Co2.Fuel.LPG).typical();
            case DISTRICT_HEAT -> Baseline.DISTRICT_HEAT_G_PER_KWH.typical();
            case ELECTRICITY -> Co2.electricity(country).gPerKwh().typical();
            // Per kWh of the generator's electricity: the CO₂ of its fuel ÷ the electricity (KAN-216).
            case GENERATOR -> line.co2Kg() != null && line.kwhYear() != null && line.kwhYear().typical() > 0
                    ? line.co2Kg().typical() * 1000 / line.kwhYear().typical()
                    : Co2.perKwh(Co2.Fuel.HEATING_OIL).typical();
            case FIREWOOD -> Co2.perKwh(Co2.Fuel.FIREWOOD).typical();
            case PELLETS -> Co2.perKwh(Co2.Fuel.PELLETS).typical();
        };
    }

    private static Result empty(Status s, int people, String currency) {
        return new Result(s, people, 0, 0, null, List.of(), false, 0, List.of(), 0, null, currency, null, null, null, 0, 0);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
