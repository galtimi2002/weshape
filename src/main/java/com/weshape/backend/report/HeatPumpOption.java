package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Boiler;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.calc.HeatPump;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Heat pumps (air-to-water; ground-source where there is a garden or land), decided with Gál Timea on 2026-11-22
 * (docs/decisions/2026-11-22-heat-pump.md):
 *
 * <ul>
 *   <li>the heat the home uses now, from the bills: every heating fuel of the baseline (piped gas, district
 *       heat, bottled gas, firewood, pellets) × its heater's efficiency; the heat pump replaces it all, heating
 *       and hot water (an air-to-water heat pump with a cylinder does both);</li>
 *   <li>electricity = heat ÷ the measured seasonal factor for the climate zone ({@link HeatPump}), at the
 *       person's own electricity price;</li>
 *   <li>equipment price from European shops, the same for every country (about 8 kW air-to-water,
 *       €3,500–12,000, docs/research/equipment-prices.md E6, E7), no installation; a ground-source heat pump
 *       also needs boreholes, which are works, not equipment: their price is "coming soon", so no money is
 *       worked out for it (2026-11-22-equipment-prices.md);</li>
 *   <li>the machine bought again in year 15 at today's price of an air heat pump (the boreholes last 50
 *       years); the price of energy +3% a year;</li>
 *   <li>owners only; not in a hot zone (no heating season); ground-source only with a garden or land.</li>
 * </ul>
 */
public final class HeatPumpOption {

    /** The machine is bought again in this year [expert: air heat pump 15 years, 15–20]. */
    public static final int REPLACE_YEAR = 15;

    public enum Status { SHOWN, NO_HEATING, NOT_OWNER, NOTHING_TO_REPLACE, NO_CLIMATE, HOT_ZONE }

    /**
     * One heat pump.
     *
     * @param factor        heat per kWh of electricity over the season
     * @param electricityKwh electricity it needs a year (range from the factor)
     * @param savingFirstYear the fuel no longer bought minus the electricity, first year (negative: dearer)
     */
    public record Variant(HeatPump.Kind kind, Range factor, Range electricityKwh, Range price, double replaceCost,
                          Range savingFirstYear, Range simplePayback, Range paybackYears, double netCash20,
                          double co2SavedKg) {
    }

    /**
     * @param heatKwh   the heat the home uses now, a year
     * @param fuelCost  what the replaced fuels cost a year
     * @param replaced  the fuels it replaces
     */
    /**
     * @param heatKwh      the heat the options give: today's, and what is wanted heated on top (KAN-215)
     * @param fuelCost     today's heating cost, with what is wanted heated as if heated as today
     * @param heatTodayKwh today's heat only
     * @param costToday    today's heating cost only
     * @param wanted       the basement or attic wanted heated; null when none
     */
    public record Result(Status status, HeatDemand.Zone zone, double heatKwh, double fuelCost, double fuelCo2Kg,
                         List<Energy> replaced, double electricityPrice, String currency, InstalledPrice.Basis basis,
                         String region, List<Variant> variants, double heatTodayKwh, double costToday,
                         WantedHeat.Wanted wanted) {
    }

    private HeatPumpOption() {
    }

    /** @param monthlyMeanC the place's monthly temperatures; null when not known */
    public static Result of(JsonNode a, String country, String currency, Baseline.Result baseline, double[] monthlyMeanC,
                            CountryTable table) {
        Set<String> uses = texts(a, "uses");
        Set<String> spaces = texts(a, "spaces");
        String ownership = a.path("ownership").asText("");
        if (!uses.contains("heating")) return empty(Status.NO_HEATING, null, currency);
        if ("rent".equals(ownership) || "shared".equals(ownership)) return empty(Status.NOT_OWNER, null, currency);
        if (monthlyMeanC == null) return empty(Status.NO_CLIMATE, null, currency);
        HeatDemand.Zone zone = Baseline.zone(DegreeDays.sum(DegreeDays.heating(monthlyMeanC)));
        if (zone == HeatDemand.Zone.HOT_HUMID || zone == HeatDemand.Zone.HOT_ARID) return empty(Status.HOT_ZONE, zone, currency);

        double heat = 0, cost = 0, co2 = 0;
        List<Energy> replaced = new ArrayList<>();
        for (Line l : baseline.lines()) {
            Double eff = efficiency(l.energy());
            if (eff == null || l.kwhYear() == null) continue;
            heat += l.kwhYear().typical() * eff;
            cost += l.costYear();
            co2 += l.co2Kg() == null ? 0 : l.co2Kg().typical();
            replaced.add(l.energy());
        }
        Optional<Line> electricity = baseline.lines().stream().filter(l -> l.energy() == Energy.ELECTRICITY
                && l.pricePerKwh() != null).findFirst();
        if (replaced.isEmpty() || electricity.isEmpty() || !(heat > 0)) {
            return empty(Status.NOTHING_TO_REPLACE, zone, currency);
        }
        // The basement or attic wanted heated: on both sides, as if today's heating heated it too (KAN-215).
        double heatToday = heat, costToday = cost;
        WantedHeat.Wanted wanted = WantedHeat.wanted(a, heat);
        if (wanted != null) {
            double k = (heat + wanted.kwh()) / heat;
            cost *= k;
            co2 *= k;
            heat += wanted.kwh();
        }
        double elecPrice = electricity.get().pricePerKwh();
        double gPerKwh = Co2.electricity(country).gPerKwh().typical();

        Band air = airBand(country, table.income(country));
        Optional<Range> airLocal = InstalledPrice.convert(air.price(), air.currency(), currency, table);
        String inCurrency = airLocal.isPresent() ? currency : "USD";
        Range airPrice = airLocal.orElseGet(() -> InstalledPrice.convert(air.price(), air.currency(), "USD", table).orElse(air.price()));

        List<Variant> variants = new ArrayList<>();
        variants.add(variant(HeatPump.Kind.AIR, zone, heat, cost, co2, elecPrice, gPerKwh, airPrice, airPrice.typical(),
                inCurrency.equals(currency)));
        boolean ground = (spaces.contains("garden") || spaces.contains("land") || spaces.contains("notSure"))
                && !"none".equals(a.path("sizes").path("garden").path("size").asText());
        if (ground) {
            // The boreholes' price is coming soon (from partner installers): the machine only, no money worked out.
            variants.add(variant(HeatPump.Kind.GROUND, zone, heat, cost, co2, elecPrice, gPerKwh, airPrice,
                    airPrice.typical(), false));
        }
        InstalledPrice.Basis basis = air.region().startsWith("global")
                ? (table.income(country) == CountryTable.Income.UNKNOWN ? InstalledPrice.Basis.GLOBAL_BAND_INCOME_UNKNOWN
                : InstalledPrice.Basis.GLOBAL_BAND) : InstalledPrice.Basis.REGIONAL;
        return new Result(Status.SHOWN, zone, heat, cost, co2, List.copyOf(replaced), elecPrice, inCurrency, basis,
                air.region(), List.copyOf(variants), heatToday, costToday, wanted);
    }

    private static Variant variant(HeatPump.Kind kind, HeatDemand.Zone zone, double heat, double fuelCost, double fuelCo2,
                                   double elecPrice, double gPerKwh, Range price, double replaceCost, boolean money) {
        Range factor = HeatPump.seasonalFactor(kind, zone);
        Range elec = HeatPump.electricityKwh(Range.exactly(heat), factor);
        // Less electricity (a better factor) saves more.
        Range saving = new Range(fuelCost - elec.high() * elecPrice, fuelCost - elec.typical() * elecPrice,
                fuelCost - elec.low() * elecPrice);
        Range simple = null, payback = null;
        double net = 0;
        if (money) {
            if (saving.low() > 0) simple = Payback.simple(price, saving);
            Double typ = saving.typical() > 0
                    ? Payback.years(price.typical(), saving.typical(), 0, REPLACE_YEAR, replaceCost) : null;
            if (typ != null) {
                double ratio = replaceCost / price.typical();
                Double lo = simple == null ? typ : Payback.years(simple.low() * saving.typical(), saving.typical(), 0,
                        REPLACE_YEAR, ratio * simple.low() * saving.typical());
                Double hi = simple == null ? null : Payback.years(simple.high() * saving.typical(), saving.typical(), 0,
                        REPLACE_YEAR, ratio * simple.high() * saving.typical());
                payback = new Range(Math.min(lo == null ? typ : lo, typ), typ, hi == null ? Payback.YEARS : Math.max(hi, typ));
            }
            net = Payback.netCash(price.typical(), saving.typical(), 0, REPLACE_YEAR, replaceCost);
        }
        double co2 = fuelCo2 - elec.typical() * gPerKwh / 1000;
        return new Variant(kind, factor, elec, price, replaceCost, saving, simple, payback, net, co2);
    }

    /** Heat from a kWh of the fuel: gas and bottled gas 83%, district heat 100%, firewood 70%, pellets 78%. */
    static Double efficiency(Energy e) {
        return switch (e) {
            case GAS, GAS_BOTTLES -> Boiler.Kind.GAS_CONDENSING.efficiency.typical();
            case DISTRICT_HEAT -> 1.0;
            case FIREWOOD -> Boiler.Kind.STOVE_MODERN.efficiency.typical();
            case PELLETS -> Boiler.Kind.PELLET_BOILER.efficiency.typical();
            case ELECTRICITY, GENERATOR -> null; // electric heating is not separated from the rest of the bill
        };
    }

    record Band(Range price, String currency, String region) {
    }

    /** An air-to-water heat pump of about 8 kW, the machine only, in European shops [E6, E7], for every country. */
    static Band airBand(String country, CountryTable.Income income) {
        return new Band(Range.of(3500, 12000), "EUR", InstalledPrice.EUROPEAN_SHOPS);
    }

    private static Result empty(Status s, HeatDemand.Zone zone, String currency) {
        return new Result(s, zone, 0, 0, 0, List.of(), 0, currency, null, null, List.of(), 0, 0, null);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
