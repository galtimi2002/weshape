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
 * Log (wood gasification) and pellet boilers, decided with Timi on 2026-11-22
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
 *   <li>installed price, our own estimate [Judgement, WeShape], marked as such: Europe log boiler with buffer
 *       tank €5,000–12,000, pellet boiler €7,000–18,000; elsewhere by income group;</li>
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

    public record Result(Status status, HeatDemand.Zone zone, double heatKwh, double fuelCost, double fuelCo2Kg,
                         List<Energy> replaced, String currency, InstalledPrice.Basis basis, String region,
                         List<Variant> variants) {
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
        if (!Eligibility.boilerFits(heat, true)) {
            return new Result(Status.LOW_DEMAND, zone, heat, cost, co2, List.copyOf(replaced), currency, null, null, List.of());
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
                List.copyOf(variants));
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
     * Installed price, per house, equipment and installation [Judgement, WeShape]: the expert gives only UK
     * examples (log boiler about £5,000, pellet about £15,000, "not verified outside the UK", §11); our
     * equipment research has a 15 kW pellet boiler at €3,500–12,000 without installation
     * (docs/research/equipment-prices.md). A log boiler includes the buffer tank it needs (§9).
     */
    static Band band(String country, CountryTable.Income income) {
        String c = country == null ? "" : country.toUpperCase(Locale.ROOT);
        if (InstalledPrice.isCentralEasternEurope(c) || InstalledPrice.isWesternEurope(c)) {
            return new Band(Range.of(5000, 12000), Range.of(7000, 18000), "EUR", "Europe");
        }
        return switch (income) {
            case LOW, LOWER_MIDDLE -> new Band(Range.of(3000, 7000), Range.of(4000, 10000), "USD", "global band, low");
            case UPPER_MIDDLE, HIGH -> new Band(Range.of(5000, 12000), Range.of(7000, 18000), "USD", "global band, medium");
            case UNKNOWN -> new Band(Range.of(3000, 12000), Range.of(4000, 18000), "USD", "global band, low to medium");
        };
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
        return new Result(s, zone, 0, 0, 0, List.of(), currency, null, null, List.of());
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
