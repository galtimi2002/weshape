package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Biogas;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.calc.Household;
import com.weshape.backend.calc.Hydro;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Small wind, micro-hydro, biogas and clean cooking, decided with Timi on 2026-11-22
 * (docs/decisions/2026-11-22-wind-water-biogas-cooking.md). The resource table ({@link Resources}) already
 * says where wind, water and biogas can apply; these work out what they would give.
 *
 * <ul>
 *   <li><b>Small wind:</b> a 5 kW turbine on a 20 m tower, owners with open land "large, like a field" (or at
 *       least 4,000 m²), where the wind at the hub is good or possible. Energy from the measured capacity
 *       factor of small turbines (2–36%, 17% on average) [expert §5, S17]; the share used at home as measured
 *       for solar without a battery ({@link SelfConsumption}, on the safe side); the left-over is worth 0.
 *       Price our own estimate, $4,000–8,000 per kW installed by income group [Judgement, WeShape]; 20 years.</li>
 *   <li><b>Micro-hydro:</b> where the resource table finds it possible; the power and the year's energy,
 *       and at most what it is worth at the person's electricity price. No price: it depends on the site
 *       (the pipe is 30–50% of the cost) [expert §11].</li>
 *   <li><b>Biogas:</b> from at least 20 kg of manure a day, owners, cooking among the uses. The gas replaces
 *       the cooking gas only (about 200 kWh of gas per person a year [expert §2]), at the person's gas
 *       price (or electricity, for electric cooking); the rest is worth 0. Price our own estimate, from the
 *       Kenyan fixed-dome example (KES 120,000–200,000) [Judgement, WeShape]; 20 years.</li>
 *   <li><b>Clean cooking:</b> everyone who cooks. Gas: an induction hob and an electric pressure cooker
 *       (150 instead of 200 kWh per person [expert §2]) at the person's prices; firewood where there is
 *       hardly a heating season: an improved stove, LPG or an electric pressure cooker [S34]. No equipment
 *       prices (not researched).</li>
 * </ul>
 */
public final class OtherOptions {

    /** The turbine, kW, and its tower, m [Decided with Timi]. */
    public static final double WIND_KW = 5;
    /** Small wind and biogas: nothing is bought again within the 20 years [expert §11: about 20 years]. */
    public static final int LIFETIME_YEARS = 20;
    /** kWh of electricity per kWh of gas for the same cooking: 150 ÷ 200 [expert §2]. */
    public static final double ELECTRIC_PER_GAS_COOKING = 150.0 / 200.0;

    // ------------------------------------------------------------------ wind

    public enum WindStatus { SHOWN, NOT_OWNER, NO_WIND_DATA, TOO_LITTLE_WIND, NO_LAND }

    /**
     * @param usedKwh  the turbine's electricity used at home (the rest is worth 0)
     * @param saving   first year's saving; null without an electricity price
     */
    public record WindResult(WindStatus status, Resources.Hub hub, Range kwhYear, Range usedKwh, Double elecPrice,
                             Range price, String currency, String region, Range saving, Range paybackYears,
                             Double netCash20, double co2SavedKg) {
    }

    // ------------------------------------------------------------------ water

    public enum HydroStatus { SHOWN, NOT_OWNER, NOT_POSSIBLE }

    /** @param worthAtMost the year's energy up to the home's use, at the person's electricity price; null without one */
    public record HydroResult(HydroStatus status, double powerW, double kwhYear, Double worthAtMost) {
    }

    // ------------------------------------------------------------------ biogas

    public enum BiogasStatus { SHOWN, NOT_OWNER, NO_COOKING, NOT_ENOUGH_MANURE }

    /**
     * @param cookingNeedKwh gas the household cooks with a year; null when the number of people is not known
     * @param replaces       what the biogas replaces: piped gas, bottled gas or electricity; null when not known
     * @param saving         first year's saving; null when it cannot be worked out
     */
    public record BiogasResult(BiogasStatus status, double manureKgPerDay, Range m3PerDay, Range kwhYear,
                               Range cookingNeedKwh, Range usedKwh, Energy replaces, Double pricePerKwh, Range price,
                               String currency, String region, Range saving, Range paybackYears, Double netCash20,
                               double co2SavedKg) {
    }

    // ------------------------------------------------------------------ cooking

    public enum CookingStatus { SHOWN, NO_COOKING }

    public enum Today { GAS, FIREWOOD_HOT, OTHER }

    /**
     * @param gasKwh          gas for cooking now, a year; null when the number of people is not known
     * @param electricKwh     electricity for the same cooking on induction
     * @param savingYear      the gas not bought − the electricity; null without both prices or the people
     */
    public record CookingResult(CookingStatus status, Today today, Range gasKwh, Range electricKwh, Double savingYear,
                                Double co2SavedKg) {
    }

    public record Result(WindResult wind, HydroResult hydro, BiogasResult biogas, CookingResult cooking) {
    }

    private OtherOptions() {
    }

    /**
     * @param monthlyMeanC the place's monthly temperatures; null when not known
     * @param found        what the maps have at the place; null when they were not read
     */
    public static Result of(JsonNode a, String country, String currency, Baseline.Result baseline, double[] monthlyMeanC,
                            Resources.Found found, CountryTable table) {
        String ownership = a.path("ownership").asText("");
        boolean owner = !"rent".equals(ownership) && !"shared".equals(ownership);
        Set<String> uses = texts(a, "uses");
        Line elec = line(baseline, Energy.ELECTRICITY);
        Double elecPrice = elec == null ? null : elec.pricePerKwh();
        double homeKwh = elec == null ? 0 : elec.amountYear();
        double gPerKwh = Co2.electricity(country).gPerKwh().typical();
        CountryTable.Income income = table.income(country);
        return new Result(wind(a, owner, found, homeKwh, elecPrice, gPerKwh, country, income, currency, table),
                hydro(a, owner, found, homeKwh, elecPrice),
                biogas(a, owner, uses, baseline, country, income, currency, table, gPerKwh),
                cooking(a, uses, baseline, country, monthlyMeanC, gPerKwh));
    }

    // ------------------------------------------------------------------ wind

    static WindResult wind(JsonNode a, boolean owner, Resources.Found found, double homeKwh, Double elecPrice,
                           double gPerKwh, String country, CountryTable.Income income, String currency, CountryTable table) {
        if (!owner) return emptyWind(WindStatus.NOT_OWNER, null);
        Resources.Hub hub = Resources.windHub(a, found);
        if (hub == null) return emptyWind(WindStatus.NO_WIND_DATA, null);
        if (hub.verdict() == Wind.Verdict.TOO_LOW) return emptyWind(WindStatus.TOO_LITTLE_WIND, hub);
        if (!enoughLand(a)) return emptyWind(WindStatus.NO_LAND, hub);

        Range kwh = Wind.annualKwh(WIND_KW);
        Range used = homeKwh > 0 ? SelfConsumption.share(kwh.typical() / homeKwh, 0).times(kwh.typical())
                : Range.exactly(0);
        Band band = windBand(income);
        Optional<Range> local = InstalledPrice.convert(band.price().times(WIND_KW), "USD", currency, table);
        String in = local.isPresent() ? currency : "USD";
        Range price = local.orElse(band.price().times(WIND_KW));
        double co2 = used.typical() * gPerKwh / 1000;
        if (elecPrice == null || elecPrice <= 0) {
            return new WindResult(WindStatus.SHOWN, hub, kwh, used, null, price, in, band.region(), null, null, null, co2);
        }
        Range saving = used.times(elecPrice);
        Money m = money(price, saving, local.isPresent());
        return new WindResult(WindStatus.SHOWN, hub, kwh, used, elecPrice, price, in, band.region(), saving, m.payback(),
                m.net(), co2);
    }

    /** Open land "large, like a field", or at least the expert's 4,000 m² when the area was typed. */
    static boolean enoughLand(JsonNode a) {
        if (!texts(a, "spaces").contains("land")) return false;
        JsonNode land = a.path("sizes").path("land");
        JsonNode m2 = land.get("m2");
        if (m2 != null && m2.isNumber()) return m2.asDouble() >= Wind.MIN_LAND_M2;
        return "large".equals(land.path("size").asText(""));
    }

    record Band(Range price, String region) {
    }

    /** Installed, per kW, US$ [Judgement, WeShape]; the expert's only example is $11,000 for a 1.2 kW rooftop turbine. */
    static Band windBand(CountryTable.Income income) {
        return switch (income) {
            case LOW, LOWER_MIDDLE -> new Band(Range.of(4000, 6000), "global band, low");
            case UPPER_MIDDLE, HIGH -> new Band(Range.of(5000, 8000), "global band, medium");
            case UNKNOWN -> new Band(Range.of(4000, 8000), "global band, low to medium");
        };
    }

    private static WindResult emptyWind(WindStatus s, Resources.Hub hub) {
        return new WindResult(s, hub, null, null, null, null, null, null, null, null, null, 0);
    }

    // ------------------------------------------------------------------ water

    static HydroResult hydro(JsonNode a, boolean owner, Resources.Found found, double homeKwh, Double elecPrice) {
        if (!owner) return new HydroResult(HydroStatus.NOT_OWNER, 0, 0, null);
        Hydro.Site site = Resources.hydroSite(a, found);
        if (site == null) return new HydroResult(HydroStatus.NOT_POSSIBLE, 0, 0, null);
        Double worth = elecPrice == null || elecPrice <= 0 || homeKwh <= 0 ? null
                : Math.min(site.annualKwh(), homeKwh) * elecPrice;
        return new HydroResult(HydroStatus.SHOWN, site.powerW(), site.annualKwh(), worth);
    }

    // ------------------------------------------------------------------ biogas

    static BiogasResult biogas(JsonNode a, boolean owner, Set<String> uses, Baseline.Result baseline, String country,
                               CountryTable.Income income, String currency, CountryTable table, double gPerKwh) {
        Map<Biogas.Animal, Integer> animals = Resources.animals(a);
        double manure = Biogas.manureKgPerDay(animals).typical();
        if (!owner) return emptyBiogas(BiogasStatus.NOT_OWNER, manure);
        if (!uses.contains("cooking")) return emptyBiogas(BiogasStatus.NO_COOKING, manure);
        if (!Eligibility.biogasFits(manure)) return emptyBiogas(BiogasStatus.NOT_ENOUGH_MANURE, manure);

        Range m3 = Biogas.manureM3PerDay(animals);
        Range kwh = Biogas.kwhPerYear(m3);
        Band band = biogasBand(income);
        Optional<Range> local = InstalledPrice.convert(band.price(), "USD", currency, table);
        String in = local.isPresent() ? currency : "USD";
        Range price = local.orElse(band.price());

        int people = a.path("people").asInt(0);
        Range need = people > 0 ? Household.cookingKwhPerPerson(region(country), Household.CookingFuel.GAS).times(people) : null;
        Line gas = line(baseline, Energy.GAS);
        Line bottles = line(baseline, Energy.GAS_BOTTLES);
        Line elec = line(baseline, Energy.ELECTRICITY);
        Energy replaces = gas != null && gas.pricePerKwh() != null ? Energy.GAS
                : bottles != null && bottles.pricePerKwh() != null ? Energy.GAS_BOTTLES
                : elec != null && elec.pricePerKwh() != null ? Energy.ELECTRICITY : null;
        if (need == null || replaces == null) {
            return new BiogasResult(BiogasStatus.SHOWN, manure, m3, kwh, need, null, replaces, null, price, in,
                    band.region(), null, null, null, 0);
        }
        double used = Math.min(kwh.typical(), need.typical());
        Range usedRange = new Range(Math.min(kwh.low(), need.low()), used, Math.min(kwh.high(), need.high()));
        double perKwh;
        double co2;
        switch (replaces) {
            case GAS -> {
                perKwh = gas.pricePerKwh();
                co2 = used * Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical() / 1000;
            }
            case GAS_BOTTLES -> {
                perKwh = bottles.pricePerKwh();
                co2 = used * Co2.perKwh(Co2.Fuel.LPG).typical() / 1000;
            }
            default -> {
                perKwh = elec.pricePerKwh() * ELECTRIC_PER_GAS_COOKING;
                co2 = used * ELECTRIC_PER_GAS_COOKING * gPerKwh / 1000;
            }
        }
        Range saving = usedRange.times(perKwh);
        Money m = money(price, saving, local.isPresent());
        return new BiogasResult(BiogasStatus.SHOWN, manure, m3, kwh, need, usedRange, replaces, perKwh, price, in,
                band.region(), saving, m.payback(), m.net(), co2);
    }

    /**
     * Installed, per household digester, US$ [Judgement, WeShape]: low and lower-middle income from the Kenyan
     * 6–10 m³ fixed dome, KES 120,000–200,000 with the building work (docs/research/equipment-prices.md, E11);
     * elsewhere $1,500–4,000.
     */
    static Band biogasBand(CountryTable.Income income) {
        return switch (income) {
            case LOW, LOWER_MIDDLE -> new Band(Range.of(900, 1600), "global band, low");
            case UPPER_MIDDLE, HIGH -> new Band(Range.of(1500, 4000), "global band, medium");
            case UNKNOWN -> new Band(Range.of(900, 4000), "global band, low to medium");
        };
    }

    private static BiogasResult emptyBiogas(BiogasStatus s, double manure) {
        return new BiogasResult(s, manure, null, null, null, null, null, null, null, null, null, null, null, null, 0);
    }

    // ------------------------------------------------------------------ cooking

    static CookingResult cooking(JsonNode a, Set<String> uses, Baseline.Result baseline, String country,
                                 double[] monthlyMeanC, double gPerKwh) {
        if (!uses.contains("cooking")) return new CookingResult(CookingStatus.NO_COOKING, Today.OTHER, null, null, null, null);
        Set<String> sources = texts(a, "sources");
        boolean gasNow = sources.contains("pipedGas") || sources.contains("gasBottles");
        boolean hot = false;
        if (monthlyMeanC != null) {
            HeatDemand.Zone zone = Baseline.zone(DegreeDays.sum(DegreeDays.heating(monthlyMeanC)));
            hot = zone == HeatDemand.Zone.HOT_HUMID || zone == HeatDemand.Zone.HOT_ARID;
        }
        Today today = gasNow ? Today.GAS : sources.contains("wood") && hot ? Today.FIREWOOD_HOT : Today.OTHER;
        if (today != Today.GAS) return new CookingResult(CookingStatus.SHOWN, today, null, null, null, null);
        int people = a.path("people").asInt(0);
        if (people <= 0) return new CookingResult(CookingStatus.SHOWN, today, null, null, null, null);
        Household.Region region = region(country);
        Range gasKwh = Household.cookingKwhPerPerson(region, Household.CookingFuel.GAS).times(people);
        Range elecKwh = Household.cookingKwhPerPerson(region, Household.CookingFuel.ELECTRIC).times(people);
        Line gas = sources.contains("pipedGas") ? line(baseline, Energy.GAS) : line(baseline, Energy.GAS_BOTTLES);
        Line elec = line(baseline, Energy.ELECTRICITY);
        Co2.Fuel fuel = sources.contains("pipedGas") ? Co2.Fuel.NATURAL_GAS : Co2.Fuel.LPG;
        double co2 = gasKwh.typical() * Co2.perKwh(fuel).typical() / 1000 - elecKwh.typical() * gPerKwh / 1000;
        Double saving = gas == null || gas.pricePerKwh() == null || elec == null || elec.pricePerKwh() == null ? null
                : gasKwh.typical() * gas.pricePerKwh() - elecKwh.typical() * elec.pricePerKwh();
        return new CookingResult(CookingStatus.SHOWN, today, gasKwh, elecKwh, saving, co2);
    }

    // ------------------------------------------------------------------ shared

    /** The expert's cooking regions: Europe, the USA and Canada, everywhere else as Africa and Latin America. */
    static Household.Region region(String country) {
        String c = country == null ? "" : country.toUpperCase(Locale.ROOT);
        if (InstalledPrice.isCentralEasternEurope(c) || InstalledPrice.isWesternEurope(c)) return Household.Region.EUROPE;
        if (c.equals("US") || c.equals("CA")) return Household.Region.USA;
        return Household.Region.AFRICA_LATAM;
    }

    record Money(Range payback, Double net) {
    }

    /** Payback and the cash after 20 years, nothing bought again; none when the price is not in the person's currency. */
    static Money money(Range price, Range saving, boolean inPersonsCurrency) {
        if (!inPersonsCurrency) return new Money(null, null);
        Range simple = saving.low() > 0 ? Payback.simple(price, saving) : null;
        Double typ = saving.typical() > 0 ? Payback.years(price.typical(), saving.typical(), 0, 0, 0) : null;
        Range payback = null;
        if (typ != null) {
            Double lo = simple == null ? typ : Payback.years(simple.low() * saving.typical(), saving.typical(), 0, 0, 0);
            Double hi = simple == null ? null : Payback.years(simple.high() * saving.typical(), saving.typical(), 0, 0, 0);
            payback = new Range(Math.min(lo == null ? typ : lo, typ), typ, hi == null ? Payback.YEARS : Math.max(hi, typ));
        }
        return new Money(payback, Payback.netCash(price.typical(), saving.typical(), 0, 0, 0));
    }

    private static Line line(Baseline.Result baseline, Energy e) {
        return baseline.lines().stream().filter(l -> l.energy() == e).findFirst().orElse(null);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
