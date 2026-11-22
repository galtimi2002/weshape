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

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * A solar water heater, decided with Timi on 2026-11-22 (docs/decisions/2026-11-22-solar-water-heater.md):
 *
 * <ul>
 *   <li>hot water: {@link #KWH_PER_PERSON} kWh of heat a person a year (expert, 40 L a day at 60 °C);</li>
 *   <li>the collector covers about 60% in central Europe (expert), more where the sun is stronger: 60% ×
 *       the place's PVGIS yield ÷ {@link #CENTRAL_EUROPE_PVOUT}, at most {@link #MAX_COVER} [Judgement, WeShape];</li>
 *   <li>it saves what heats the water now, taken in this order: piped gas, district heat, bottled gas,
 *       electricity, firewood, pellets, at the person's own price per kWh and the heater's efficiency;</li>
 *   <li>1–1.5 m² of collector a person (expert); on the roof or in the garden; owners only;</li>
 *   <li>installed price: the expert's estimate for 4–6 m² with a tank, $1,500–4,000, and $1,000–2,500 in
 *       low and lower-middle income countries [Judgement]; for another number of people half the price is
 *       fixed, half follows the size [Judgement];</li>
 *   <li>lasts about 20 years (expert): nothing replaced; the price of energy +3% a year.</li>
 * </ul>
 */
public final class SolarWaterHeater {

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

    public enum Status { SHOWN, NO_HOT_WATER, NO_PEOPLE, NO_PLACE, NOT_OWNER, NOTHING_TO_REPLACE, NO_SOLAR_DATA }

    /**
     * @param replaces     what it saves (the baseline line it takes from)
     * @param efficiency   of the heater it relieves
     * @param fuelSavedKwh the fuel (or electricity) not bought any more, kWh a year
     */
    public record Result(Status status, int people, double heatKwh, double cover, Range areaM2, Energy replaces,
                         double efficiency, double fuelSavedKwh, double pricePerKwh, double savingFirstYear, Range price,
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
        if (people <= 0) return empty(Status.NO_PEOPLE, people, currency);
        boolean garden = (spaces.contains("garden") || spaces.contains("notSure"))
                && !"none".equals(a.path("sizes").path("garden").path("size").asText());
        if (!spaces.contains("roof") && !spaces.contains("notSure") && !garden && !spaces.contains("land")) {
            return empty(Status.NO_PLACE, people, currency);
        }
        if ("rent".equals(ownership) || "shared".equals(ownership)) return empty(Status.NOT_OWNER, people, currency);
        Optional<Line> replaced = replaced(baseline);
        if (replaced.isEmpty()) return empty(Status.NOTHING_TO_REPLACE, people, currency);
        if (!(pvout > 0)) return empty(Status.NO_SOLAR_DATA, people, currency);

        Line line = replaced.get();
        double heat = people * KWH_PER_PERSON;
        double cover = Math.min(MAX_COVER, CENTRAL_EUROPE_COVER * pvout / CENTRAL_EUROPE_PVOUT);
        double efficiency = efficiency(line.energy());
        double fuel = heat * cover / efficiency;
        double saving = fuel * line.pricePerKwh();
        Range area = M2_PER_PERSON.times(people);

        CountryTable.Income income = table.income(country);
        Range usd = income == CountryTable.Income.LOW || income == CountryTable.Income.LOWER_MIDDLE
                ? Range.of(1000, 2500) : income == CountryTable.Income.UNKNOWN ? Range.of(1000, 4000) : Range.of(1500, 4000);
        InstalledPrice.Basis basis = income == CountryTable.Income.UNKNOWN
                ? InstalledPrice.Basis.GLOBAL_BAND_INCOME_UNKNOWN : InstalledPrice.Basis.GLOBAL_BAND;
        usd = usd.times(FIXED_SHARE + (1 - FIXED_SHARE) * people / PRICE_PEOPLE);
        Optional<Range> local = InstalledPrice.convert(usd, "USD", currency, table);
        Range price = local.orElse(usd);
        String inCurrency = local.isPresent() ? currency : "USD";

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
        double co2 = fuel * gPerKwh(line.energy(), country) / 1000;
        return new Result(Status.SHOWN, people, heat, cover, area, line.energy(), efficiency, fuel, line.pricePerKwh(),
                saving, price, inCurrency, basis, simple, payback, net, co2);
    }

    /** What heats the water now: the first of piped gas, district heat, bottled gas, electricity, firewood, pellets. */
    static Optional<Line> replaced(Baseline.Result baseline) {
        for (Energy e : new Energy[] {Energy.GAS, Energy.DISTRICT_HEAT, Energy.GAS_BOTTLES, Energy.ELECTRICITY,
                Energy.FIREWOOD, Energy.PELLETS}) {
            Optional<Line> l = baseline.lines().stream()
                    .filter(x -> x.energy() == e && x.pricePerKwh() != null && x.pricePerKwh() > 0).findFirst();
            if (l.isPresent()) return l;
        }
        return Optional.empty();
    }

    static double efficiency(Energy e) {
        return switch (e) {
            case GAS, GAS_BOTTLES -> Boiler.Kind.GAS_CONDENSING.efficiency.typical();
            case DISTRICT_HEAT -> 1.0;
            case ELECTRICITY -> ELECTRIC_EFFICIENCY;
            case FIREWOOD -> Boiler.Kind.LOG_BOILER.efficiency.typical();
            case PELLETS -> Boiler.Kind.PELLET_BOILER.efficiency.typical();
        };
    }

    private static double gPerKwh(Energy e, String country) {
        return switch (e) {
            case GAS -> Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical();
            case GAS_BOTTLES -> Co2.perKwh(Co2.Fuel.LPG).typical();
            case DISTRICT_HEAT -> Baseline.DISTRICT_HEAT_G_PER_KWH.typical();
            case ELECTRICITY -> Co2.electricity(country).gPerKwh().typical();
            case FIREWOOD -> Co2.perKwh(Co2.Fuel.FIREWOOD).typical();
            case PELLETS -> Co2.perKwh(Co2.Fuel.PELLETS).typical();
        };
    }

    private static Result empty(Status s, int people, String currency) {
        return new Result(s, people, 0, 0, null, null, 0, 0, 0, 0, null, currency, null, null, null, 0, 0);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
