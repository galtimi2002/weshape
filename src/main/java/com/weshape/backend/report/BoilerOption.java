package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Boiler;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.Firewood;
import com.weshape.backend.calc.HeatDemand;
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
import java.util.Set;

/**
 * Log (wood gasification) and pellet boilers, decided with Gál Timea on 2026-11-22
 * (docs/decisions/2026-11-22-boilers.md):
 *
 * <ul>
 *   <li>shown for an owned house with a garden or land (taken as the expert's "rural or edge-of-village"),
 *       heating among the uses, the heat today above 15 MWh a year [expert input §9, Judgement], not in a hot
 *       zone;</li>
 *   <li>the heat the home uses now from the bills, as for the heat pump (every heating fuel × its heater's
 *       efficiency, heating and hot water); the boiler replaces it all;</li>
 *   <li>the fuel the boiler needs = heat ÷ its measured efficiency ({@link Boiler}); its price only the person's
 *       own (the firewood or pellet price they gave); without one the page gives the amount and asks for the
 *       local price, with no money worked out;</li>
 *   <li>equipment price from European shops, no installation ({@link #band});</li>
 *   <li>20 years, nothing bought again; upkeep described, not counted in the money.</li>
 * </ul>
 */
public final class BoilerOption {

    public enum Status {
        SHOWN, NO_HEATING, NOT_OWNER, NOT_A_HOUSE, NO_GARDEN, NO_CLIMATE, HOT_ZONE, NOTHING_TO_REPLACE,
        LOW_DEMAND
    }

    /** Log boiler or pellet boiler. */
    public enum Kind {
        LOG(Boiler.Kind.LOG_BOILER, Energy.FIREWOOD, Co2.Fuel.FIREWOOD),
        PELLET(Boiler.Kind.PELLET_BOILER, Energy.PELLETS, Co2.Fuel.PELLETS);

        public final Boiler.Kind boiler;
        public final Energy fuel;
        final Co2.Fuel co2;

        Kind(Boiler.Kind boiler, Energy fuel, Co2.Fuel co2) {
            this.boiler = boiler;
            this.fuel = fuel;
            this.co2 = co2;
        }
    }

    /**
     * One boiler.
     *
     * @param fuelKwh         the fuel it burns a year, kWh (the best efficiency gives the least)
     * @param amount          the same in stacked m³ of wood or kg of pellets
     * @param fuelPricePerKwh the person's own price of this fuel; null when not given
     * @param fuelCostYear    the fuel a year at that price; null without a price
     * @param savingFirstYear today's fuels − the new fuel, first year; null without a price
     */
    public record Variant(Kind kind, Range fuelKwh, Range amount, Double fuelPricePerKwh, Range fuelCostYear,
                          Range price, Range savingFirstYear, Range simplePayback, Range paybackYears, Double netCash20,
                          double co2SavedKg) {

        public boolean hasMoney() {
            return savingFirstYear != null;
        }
    }

    /** As {@link HeatPumpOption.Result}: heat and cost with the basement or attic wanted heated (KAN-215). */
    public record Result(Status status, HeatDemand.Zone zone, double heatKwh, double fuelCost, double fuelCo2Kg,
                         List<Energy> replaced, String currency, InstalledPrice.Basis basis, String region,
                         List<Variant> variants, double heatTodayKwh, double costToday, WantedHeat.Wanted wanted) {
    }

    record Band(Range log, Range pellet, String currency, String region) {
    }

    private BoilerOption() {
    }

    /** @param monthlyMeanC the place's monthly temperatures; null when not known */
    public static Result of(JsonNode a, String country, String currency, Baseline.Result baseline, double[] monthlyMeanC,
                            CountryTable table) {
        Set<String> uses = texts(a, "uses");
        Set<String> spaces = texts(a, "spaces");
        String ownership = a.path("ownership").asText("");
        if (!uses.contains("heating")) return empty(Status.NO_HEATING, null, currency);
        if ("rent".equals(ownership) || "shared".equals(ownership)) return empty(Status.NOT_OWNER, null, currency);
        if (!"house".equals(a.path("type").asText(""))) return empty(Status.NOT_A_HOUSE, null, currency);
        boolean garden = spaces.contains("land") || (spaces.contains("garden")
                && !"none".equals(a.path("sizes").path("garden").path("size").asText()));
        if (!garden) return empty(Status.NO_GARDEN, null, currency);
        if (monthlyMeanC == null) return empty(Status.NO_CLIMATE, null, currency);
        HeatDemand.Zone zone = Baseline.zone(DegreeDays.sum(DegreeDays.heating(monthlyMeanC)));
        if (zone == HeatDemand.Zone.HOT_HUMID || zone == HeatDemand.Zone.HOT_ARID) return empty(Status.HOT_ZONE, zone, currency);

        double heat = 0, cost = 0, co2 = 0;
        List<Energy> replaced = new ArrayList<>();
        for (Line l : baseline.lines()) {
            Double eff = HeatPumpOption.efficiency(l.energy());
            if (eff == null || l.kwhYear() == null) continue;
            heat += l.kwhYear().typical() * eff;
            cost += l.costYear();
            co2 += l.co2Kg() == null ? 0 : l.co2Kg().typical();
            replaced.add(l.energy());
        }
        if (replaced.isEmpty() || !(heat > 0)) return empty(Status.NOTHING_TO_REPLACE, zone, currency);
        // The basement or attic wanted heated: on both sides, as if today's heating heated it too (KAN-215).
        double heatToday = heat, costToday = cost;
        WantedHeat.Wanted wanted = WantedHeat.wanted(a, heat);
        if (wanted != null) {
            double k = (heat + wanted.kwh()) / heat;
            cost *= k;
            co2 *= k;
            heat += wanted.kwh();
        }
        if (!Eligibility.boilerFits(heat, true)) {
            return new Result(Status.LOW_DEMAND, zone, heat, cost, co2, List.copyOf(replaced), currency, null, null,
                    List.of(), heatToday, costToday, wanted);
        }

        CountryTable.Income income = table.income(country);
        Band band = band(country, income);
        boolean converts = InstalledPrice.convert(band.log(), band.currency(), currency, table).isPresent();
        String inCurrency = converts ? currency : "USD";
        Firewood.Kind wood = woodKind(a);
        List<Variant> variants = new ArrayList<>();
        for (Kind k : Kind.values()) {
            Range p = k == Kind.LOG ? band.log() : band.pellet();
            Range price = InstalledPrice.convert(p, band.currency(), inCurrency, table).orElse(p);
            Double own = baseline.lines().stream().filter(l -> l.energy() == k.fuel && l.pricePerKwh() != null
                    && l.pricePerKwh() > 0).map(Line::pricePerKwh).findFirst().orElse(null);
            variants.add(variant(k, heat, cost, co2, wood, own, price, converts));
        }
        InstalledPrice.Basis basis = band.region().startsWith("global")
                ? (income == CountryTable.Income.UNKNOWN ? InstalledPrice.Basis.GLOBAL_BAND_INCOME_UNKNOWN
                : InstalledPrice.Basis.GLOBAL_BAND) : InstalledPrice.Basis.REGIONAL;
        return new Result(Status.SHOWN, zone, heat, cost, co2, List.copyOf(replaced), inCurrency, basis, band.region(),
                List.copyOf(variants), heatToday, costToday, wanted);
    }

    private static Variant variant(Kind k, double heat, double todayCost, double todayCo2, Firewood.Kind wood,
                                   Double pricePerKwh, Range price, boolean money) {
        Range fuel = Boiler.fuelKwh(Range.exactly(heat), k.boiler);
        Range amount = k == Kind.LOG
                ? Firewood.m3For(Range.exactly(heat), wood, k.boiler)
                : Boiler.pelletTonnes(Range.exactly(heat), k.boiler).times(1000);
        double co2 = todayCo2 - Co2.kg(Range.exactly(fuel.typical()), Co2.perKwh(k.co2)).typical();
        if (pricePerKwh == null) {
            return new Variant(k, fuel, amount, null, null, price, null, null, null, null, co2);
        }
        Range fuelCost = fuel.times(pricePerKwh);
        // Less fuel (a better efficiency) saves more.
        Range saving = new Range(todayCost - fuelCost.high(), todayCost - fuelCost.typical(), todayCost - fuelCost.low());
        Range simple = null, payback = null;
        Double net = null;
        if (money) {
            if (saving.low() > 0) simple = Payback.simple(price, saving);
            Double typ = saving.typical() > 0 ? Payback.years(price.typical(), saving.typical(), 0, 0, 0) : null;
            if (typ != null) {
                Double lo = simple == null ? typ : Payback.years(simple.low() * saving.typical(), saving.typical(), 0, 0, 0);
                Double hi = simple == null ? null : Payback.years(simple.high() * saving.typical(), saving.typical(), 0, 0, 0);
                payback = new Range(Math.min(lo == null ? typ : lo, typ), typ, hi == null ? Payback.YEARS : Math.max(hi, typ));
            }
            net = Payback.netCash(price.typical(), saving.typical(), 0, 0, 0);
        }
        return new Variant(k, fuel, amount, pricePerKwh, fuelCost, price, saving, simple, payback, net, co2);
    }

    /**
     * Equipment price, the same for every country (2026-11-22-equipment-prices.md), no installation: a 25 kW log
     * (wood gasification) boiler €4,960–8,900 in shops (Atmos GS 25 to DC25GSE, E12) with the 1,000 L buffer tank it
     * needs €940–1,330 (E13), together €5,900–10,200; a 15 kW pellet boiler with burner and hopper €3,500–12,000
     * (E9, E10; premium brands [Judgement]).
     */
    static Band band(String country, CountryTable.Income income) {
        return new Band(Range.of(5900, 10200), Range.of(3500, 12000), "EUR", InstalledPrice.EUROPEAN_SHOPS);
    }

    private static Firewood.Kind woodKind(JsonNode a) {
        String k = a.path("firewoodKind").asText("");
        try {
            return k.isEmpty() ? Firewood.Kind.UNKNOWN : Firewood.Kind.valueOf(k.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Firewood.Kind.UNKNOWN;
        }
    }

    private static Result empty(Status s, HeatDemand.Zone zone, String currency) {
        return new Result(s, zone, 0, 0, 0, List.of(), currency, null, null, List.of(), 0, 0, null);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
