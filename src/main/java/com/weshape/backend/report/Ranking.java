package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.HeatPump;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.calc.Scoring.Criterion;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ranks the options of the report on the expert's eight criteria with the weights of the person's priority
 * (docs/decisions/2026-11-22-ranking.md; the numbers in calc/scoring.xlsx, docs/decisions/2026-11-17-scoring-inputs.md).
 *
 * <p>Our own tiers, to be confirmed by the expert [Judgement, WeShape]:
 * <ul>
 *   <li><b>maintenance</b> (0 = a yearly check, 100 = daily work): balcony solar 0, rooftop solar 10, with a battery
 *       10, heat pump 15, solar water heater 20, small wind 40, micro-hydro 50, pellet boiler 60, log boiler 85,
 *       biogas 90;</li>
 *   <li><b>reliability</b>, the hours a day it serves on its own: solar without a battery 9 (the daylight hours),
 *       with a battery 23, the solar water heater with its tank 23, heat pumps, boilers and biogas 23, small wind 12;</li>
 *   <li><b>site fit</b>: at least twice the space needed (a large space) 100, enough 75, "not sure" or tight 40;
 *       options that need no space of their own 75.</li>
 * </ul>
 * The expert's limits: no payback within 20 years, or savings under 10% of the bills: not recommended; under 25%
 * of the demand it targets: an add-on, scored but not a main option. Options without a price (or the person's
 * own fuel price) are not ranked; they are listed with what is missing.
 */
public final class Ranking {

    /** Our own tiers [Judgement, WeShape]. */
    static final int MAINT_BALCONY = 0, MAINT_ROOFTOP = 10, MAINT_HEAT_PUMP = 15, MAINT_SOLAR_WATER = 20,
            MAINT_WIND = 40, MAINT_HYDRO = 50, MAINT_PELLET = 60, MAINT_LOG = 85, MAINT_BIOGAS = 90;
    static final double HOURS_SOLAR = 9, HOURS_ALL_DAY = 23, HOURS_WIND = 12;
    static final int SITE_ROOMY = 100, SITE_ENOUGH = 75, SITE_TIGHT = 40;

    /**
     * One option as it enters the ranking.
     *
     * @param price          the equipment, in the person's currency
     * @param paybackYears   central; null when it does not pay back within 20 years
     * @param coverage       share of the demand it targets that it covers, 0–1
     * @param savingRange    first year's saving, low to high
     * @param paybackRange   payback, low to high; null when it does not pay back within 20 years
     * @param perUnit        the price per kWp (per kW for wind) and the size, as in the sample report's
     *                       "Total price = price per kWp × installed capacity"; null where that does not fit
     */
    public record Candidate(String name, Range price, Double paybackYears, double savingFirstYear, double coverage,
                            double co2SavedKg, int maintenance, double reliabilityHours, int siteFit, Double netCash20,
                            Range savingRange, Range paybackRange, Cash cash, PerUnit perUnit) {

        public Candidate(String name, Range price, Double paybackYears, double savingFirstYear, double coverage,
                         double co2SavedKg, int maintenance, double reliabilityHours, int siteFit, Double netCash20,
                         Range savingRange, Range paybackRange, Cash cash) {
            this(name, price, paybackYears, savingFirstYear, coverage, co2SavedKg, maintenance, reliabilityHours, siteFit,
                    netCash20, savingRange, paybackRange, cash, null);
        }
    }

    /**
     * The price per unit of size: the total price divided by the size, so for a small system it includes its share of
     * the parts that cost the same whatever the size.
     *
     * @param unit "kWp" (solar panels) or "kW" (a wind turbine)
     */
    public record PerUnit(Range price, double size, String unit) {

        static PerUnit of(Range total, double size, String unit) {
            return new PerUnit(total.times(1 / size), size, unit);
        }
    }

    /**
     * What the money over the years needs besides the price and the saving, for the sensitivity page.
     *
     * @param degradation  the share the saving loses each year (solar panels), 0 otherwise
     * @param replaceYear  the year a part is bought again, 0 for none
     * @param todayCost    for the heating options: what the fuels they replace cost today; null otherwise
     */
    public record Cash(double degradation, int replaceYear, double replaceCost, Double todayCost) {
        static final Cash NONE = new Cash(0, 0, 0, null);
    }

    /**
     * @param values  shares as 0–1 (savings, coverage, environment), years, € (upfront), tiers and hours
     * @param points  each criterion's weighted points (weight × 0–100 points), adding up to the score
     */
    public record Scored(Candidate candidate, Map<Criterion, Double> values, Map<Criterion, Double> points, double score) {

        public String label() {
            return Ranking.label(score);
        }
    }

    /** An option that is not ranked, and why. */
    public record Left(String name, String reason) {
    }

    /**
     * @param ranked           the main options, best first
     * @param addOns           under 25% of the demand they target: scored, best first
     * @param notRecommended   over the expert's limits
     * @param needsPrice       could suit, but a price is missing
     * @param billsYear        what the person pays today, the base of the savings
     * @param co2Year          today's CO₂, kg, the base of the environmental benefit
     * @param candidates       every option with a price, ranked or not, for the sensitivity page
     */
    public record Result(Scoring.Priority priority, Map<Criterion, Double> weights, List<Scored> ranked,
                         List<Scored> addOns, List<Left> notRecommended, List<Left> needsPrice, double billsYear,
                         double co2Year, List<Candidate> candidates) {

        /** The same ranking without these options anywhere (a protected area rules them out). */
        public Result without(Set<String> names) {
            if (names.isEmpty()) return this;
            return new Result(priority, weights,
                    ranked.stream().filter(s -> !names.contains(s.candidate().name())).toList(),
                    addOns.stream().filter(s -> !names.contains(s.candidate().name())).toList(),
                    notRecommended.stream().filter(l -> !names.contains(l.name())).toList(),
                    needsPrice.stream().filter(l -> !names.contains(l.name())).toList(), billsYear, co2Year,
                    candidates.stream().filter(c -> !names.contains(c.name())).toList());
        }

        /** Every scored option, the main ones first. */
        public List<Scored> scored() {
            List<Scored> all = new ArrayList<>(ranked);
            all.addAll(addOns);
            return all;
        }

        /** The option's number in the ranked options table (1 the best), or null when it was not ranked. */
        public Integer rank(String name) {
            List<Scored> all = scored();
            for (int i = 0; i < all.size(); i++) if (all.get(i).candidate().name().equals(name)) return i + 1;
            return null;
        }
    }

    private Ranking() {
    }

    /** The options' results as they appear on the pages; any of them null when that page was not made. */
    public record Options(RooftopSolar.Result rooftop, BalconySolar.Result balcony, SolarWaterHeater.Result water,
                          HeatPumpOption.Result heatPump, BoilerOption.Result boilers, OtherOptions.Result other) {
    }

    public static Result of(JsonNode a, String currency, Baseline.Result baseline, Options o, Scoring scoring,
                            CountryTable table) {
        Scoring.Priority priority = priority(a);
        double homeKwh = baseline.lines().stream().filter(l -> l.energy() == Baseline.Energy.ELECTRICITY)
                .mapToDouble(Baseline.Line::amountYear).findFirst().orElse(0);
        double bills = baseline.costYear();
        double co2 = baseline.co2Kg() == null ? 0 : baseline.co2Kg().typical();
        List<Candidate> candidates = new ArrayList<>();
        List<Left> needsPrice = new ArrayList<>();
        Set<String> spaces = texts(a, "spaces");

        if (o.rooftop() != null && o.rooftop().status() == RooftopSolar.Status.SHOWN) {
            RooftopSolar.Result r = o.rooftop();
            for (RooftopSolar.Variant v : r.variants()) {
                String name = rooftopName(r, v);
                if (r.perWatt().inUsd()) {
                    needsPrice.add(new Left(name, "no exchange rate for your currency: the price is only in US dollars"));
                    continue;
                }
                int site = v.roofLimited() || !spaces.contains("roof") ? SITE_TIGHT
                        : r.roofKwp().typical() >= 2 * v.kWp() ? SITE_ROOMY : SITE_ENOUGH;
                candidates.add(new Candidate(name, v.price(), central(v.paybackYears()), v.savingFirstYear().typical(),
                        share(v.usedKwh().typical(), homeKwh), v.co2SavedKg(), MAINT_ROOFTOP,
                        v.battery() != null ? HOURS_ALL_DAY : HOURS_SOLAR, site, v.netCash20(), v.savingFirstYear(), v.paybackYears(),
                        new Cash(Payback.PV_DEGRADATION, RooftopSolar.INVERTER_YEAR,
                                v.inverterCost() + (v.battery() == null ? 0 : v.battery().cost()), null),
                        v.battery() == null ? PerUnit.of(v.price(), v.kWp(), "kWp") : null));
            }
        }
        if (o.balcony() != null && o.balcony().status() == BalconySolar.Status.SHOWN) {
            BalconySolar.Result b = o.balcony();
            String name = balconyName(b);
            if (!currency.equals(b.currency())) {
                needsPrice.add(new Left(name, "no exchange rate for your currency: the price is only in US dollars"));
            } else {
                String size = a.path("sizes").path("balcony").path("size").asText("");
                candidates.add(new Candidate(name, b.price(), central(b.paybackYears()), b.savingFirstYear().typical(),
                        share(b.usedKwh().typical(), homeKwh), b.co2SavedKg(), MAINT_BALCONY, HOURS_SOLAR,
                        "large".equals(size) ? SITE_ROOMY : SITE_ENOUGH, b.netCash20(), b.savingFirstYear(), b.paybackYears(),
                        new Cash(Payback.PV_DEGRADATION, 0, 0, null), PerUnit.of(b.price(), b.watts() / 1000, "kWp")));
            }
        }
        if (o.water() != null && o.water().status() == SolarWaterHeater.Status.SHOWN) {
            SolarWaterHeater.Result w = o.water();
            if (!currency.equals(w.currency())) {
                needsPrice.add(new Left("Solar water heater", "no exchange rate for your currency: the price is only in US dollars"));
            } else {
                candidates.add(new Candidate("Solar water heater", w.price(), central(w.paybackYears()), w.savingFirstYear(),
                        Math.min(1, w.cover()), w.co2SavedKg(), MAINT_SOLAR_WATER, HOURS_ALL_DAY, SITE_ENOUGH,
                        w.netCash20(), Range.exactly(w.savingFirstYear()), w.paybackYears(), Cash.NONE));
            }
        }
        if (o.heatPump() != null && o.heatPump().status() == HeatPumpOption.Status.SHOWN) {
            HeatPumpOption.Result h = o.heatPump();
            for (HeatPumpOption.Variant v : h.variants()) {
                String name = HeatPumpPage.title(v);
                if (v.kind() == HeatPump.Kind.GROUND) {
                    needsPrice.add(new Left(name, "the boreholes are building work: their price is " + Installers.SOON_SHORT));
                    continue;
                }
                if (!currency.equals(h.currency())) {
                    needsPrice.add(new Left(name, "no exchange rate for your currency: the price is only in US dollars"));
                    continue;
                }
                int site = v.kind() == HeatPump.Kind.GROUND && roomyGround(a, spaces) ? SITE_ROOMY : SITE_ENOUGH;
                candidates.add(new Candidate(name, v.price(), central(v.paybackYears()), v.savingFirstYear().typical(), 1,
                        v.co2SavedKg(), MAINT_HEAT_PUMP, HOURS_ALL_DAY, site, v.netCash20(), v.savingFirstYear(), v.paybackYears(),
                        new Cash(0, HeatPumpOption.REPLACE_YEAR, v.replaceCost(), h.fuelCost())));
            }
        }
        if (o.boilers() != null && o.boilers().status() == BoilerOption.Status.SHOWN) {
            BoilerOption.Result br = o.boilers();
            for (BoilerOption.Variant v : br.variants()) {
                String name = BoilerPage.title(v.kind());
                if (!v.hasMoney()) {
                    needsPrice.add(new Left(name, "needs your local " + (v.kind() == BoilerOption.Kind.LOG ? "firewood" : "pellet")
                            + " price"));
                    continue;
                }
                if (!currency.equals(br.currency())) {
                    needsPrice.add(new Left(name, "no exchange rate for your currency: the price is only in US dollars"));
                    continue;
                }
                candidates.add(new Candidate(name, v.price(), central(v.paybackYears()), v.savingFirstYear().typical(), 1,
                        v.co2SavedKg(), v.kind() == BoilerOption.Kind.LOG ? MAINT_LOG : MAINT_PELLET, HOURS_ALL_DAY,
                        roomyGround(a, spaces) ? SITE_ROOMY : SITE_ENOUGH, v.netCash20(), v.savingFirstYear(), v.paybackYears(),
                        new Cash(0, 0, 0, br.fuelCost())));
            }
        }
        if (o.other() != null) {
            OtherOptions.WindResult w = o.other().wind();
            if (w.status() == OtherOptions.WindStatus.SHOWN) {
                String name = WIND_NAME;
                if (w.saving() == null || !currency.equals(w.currency())) {
                    needsPrice.add(new Left(name, w.saving() == null ? "needs your electricity price"
                            : "no exchange rate for your currency: the price is only in US dollars"));
                } else {
                    JsonNode m2 = a.path("sizes").path("land").get("m2");
                    int site = m2 != null && m2.isNumber() && m2.asDouble() >= 2 * com.weshape.backend.calc.Wind.MIN_LAND_M2
                            ? SITE_ROOMY : SITE_ENOUGH;
                    candidates.add(new Candidate(name, w.price(), central(w.paybackYears()), w.saving().typical(),
                            share(w.usedKwh().typical(), homeKwh), w.co2SavedKg(), MAINT_WIND, HOURS_WIND, site,
                            w.netCash20(), w.saving(), w.paybackYears(), Cash.NONE,
                            PerUnit.of(w.price(), w.turbine().kw(), "kW")));
                }
            }
            if (o.other().hydro().status() == OtherOptions.HydroStatus.SHOWN) {
                needsPrice.add(new Left("Small water turbine", "the price depends on the site: ask an installer"));
            }
            OtherOptions.BiogasResult g = o.other().biogas();
            if (g.status() == OtherOptions.BiogasStatus.SHOWN) {
                if (g.price() == null || g.saving() == null) {
                    needsPrice.add(new Left("Biogas from manure", g.price() == null
                            ? "the digester is building work: its price is " + Installers.SOON_SHORT
                            : g.cookingNeedKwh() == null ? "needs how many people cook" : "needs your cooking fuel's price"));
                } else {
                    double cover = g.cookingNeedKwh() == null ? 0 : share(g.usedKwh().typical(), g.cookingNeedKwh().typical());
                    candidates.add(new Candidate("Biogas from manure", g.price(), central(g.paybackYears()),
                            g.saving().typical(), cover, g.co2SavedKg(), MAINT_BIOGAS, HOURS_ALL_DAY, SITE_ENOUGH,
                            g.netCash20(), g.saving(), g.paybackYears(), Cash.NONE));
                }
            }
            if (o.other().cooking().today() == OtherOptions.Today.GAS) {
                needsPrice.add(new Left("Induction hob and pressure cooker", "no equipment price yet: compare in local shops"));
            }
        }

        double limitYears = scoring.limit(Scoring.Limit.PAYBACK_MAX_YEARS);
        double minSavings = scoring.limit(Scoring.Limit.SAVINGS_MIN_SHARE);
        double minCover = scoring.limit(Scoring.Limit.COVERAGE_MIN_SHARE);
        List<Scored> ranked = new ArrayList<>();
        List<Scored> addOns = new ArrayList<>();
        List<Left> notRecommended = new ArrayList<>();
        for (Candidate c : candidates) {
            if (c.paybackYears() == null || c.paybackYears() > limitYears) {
                notRecommended.add(new Left(c.name(), c.savingFirstYear() <= 0
                        ? "no payback: it costs more to run than what you use today"
                        : "pays back in more than " + Math.round(limitYears) + " years"));
                continue;
            }
            Scored s = score(c, priority, scoring, currency, table, bills, co2);
            if (c.coverage() < share01(minCover)) {
                addOns.add(s);
            } else if (bills > 0 && c.savingFirstYear() / bills < share01(minSavings)) {
                notRecommended.add(new Left(c.name(), "saves under " + Math.round(share01(minSavings) * 100)
                        + "% of your bills"));
            } else {
                ranked.add(s);
            }
        }
        Comparator<Scored> best = Comparator.comparingDouble((Scored s) -> s.score()).reversed();
        ranked.sort(best);
        addOns.sort(best);
        return new Result(priority, scoring.weights().get(priority), List.copyOf(ranked), List.copyOf(addOns),
                List.copyOf(notRecommended), List.copyOf(needsPrice), bills, co2, List.copyOf(candidates));
    }

    static Scored score(Candidate c, Scoring.Priority p, Scoring scoring, String currency, CountryTable table,
                        double bills, double co2) {
        Map<Criterion, Double> values = new EnumMap<>(Criterion.class);
        values.put(Criterion.PAYBACK, c.paybackYears());
        values.put(Criterion.SAVINGS, bills > 0 ? c.savingFirstYear() / bills : 0);
        values.put(Criterion.COVERAGE, c.coverage());
        values.put(Criterion.UPFRONT, InstalledPrice.convert(c.price(), currency, "EUR", table)
                .map(Range::typical).orElse(Double.NaN));
        values.put(Criterion.MAINTENANCE, (double) c.maintenance());
        values.put(Criterion.ENVIRONMENT, co2 > 0 ? c.co2SavedKg() / co2 : 0);
        values.put(Criterion.RELIABILITY, c.reliabilityHours());
        values.put(Criterion.SITE_FIT, (double) c.siteFit());
        if (values.get(Criterion.UPFRONT).isNaN()) values.remove(Criterion.UPFRONT);
        Map<Criterion, Double> points = new EnumMap<>(Criterion.class);
        double total = 0;
        for (Map.Entry<Criterion, Double> w : scoring.weights().get(p).entrySet()) {
            Double v = values.get(w.getKey());
            double pts = v == null ? 0 : w.getValue() * scoring.points(w.getKey(), v);
            points.put(w.getKey(), pts);
            total += pts;
        }
        return new Scored(c, values, points, total);
    }

    /** The sample report's labels: 80 and above excellent, 65–79 good, 50–64 possible, below 50 weak. */
    static String label(double score) {
        if (score >= 80) return "Excellent fit";
        if (score >= 65) return "Good fit";
        if (score >= 50) return "Possible";
        return "Weak fit";
    }

    static Scoring.Priority priority(JsonNode a) {
        return switch (a.path("priority").asText("balanced")) {
            case "upfront" -> Scoring.Priority.UPFRONT;
            case "running" -> Scoring.Priority.RUNNING;
            case "environment" -> Scoring.Priority.ENVIRONMENT;
            case "reliable" -> Scoring.Priority.RELIABLE;
            default -> Scoring.Priority.BALANCED;
        };
    }

    /** A limit given as a share (0.1) or as a percentage (10) in the workbook. */
    static double share01(double v) {
        return v > 1 ? v / 100 : v;
    }

    private static boolean roomyGround(JsonNode a, Set<String> spaces) {
        return spaces.contains("land") || "large".equals(a.path("sizes").path("garden").path("size").asText(""));
    }

    private static Double central(Range payback) {
        return payback == null ? null : payback.typical();
    }

    private static double share(double part, double whole) {
        return whole > 0 ? Math.min(1, part / whole) : 0;
    }

    /** The names in the ranking, also used to number the option pages. */
    static String rooftopName(RooftopSolar.Result r, RooftopSolar.Variant v) {
        // The two larger systems have the same panels: "no battery" and "+ battery" tell them apart.
        boolean sameWithBattery = r.variants().stream().anyMatch(x -> x.battery() != null
                && Math.abs(x.kWp() - v.kWp()) < 0.05);
        return "Rooftop solar, " + one(v.kWp()) + " kWp"
                + (v.battery() != null ? " + " + one(v.battery().kwh()) + " kWh battery"
                : sameWithBattery ? ", no battery" : "");
    }

    static String balconyName(BalconySolar.Result b) {
        return "Balcony solar (" + Math.round(b.watts()) + " W)";
    }

    static final String WATER_NAME = "Solar water heater";
    /** One name for either turbine (5 kW, or 1 kW where only that fits); its page says which. */
    static final String WIND_NAME = "Small wind turbine";

    private static String one(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static Set<String> texts(JsonNode a, String field) {
        Set<String> out = new LinkedHashSet<>();
        JsonNode n = a.get(field);
        if (n != null && n.isArray()) n.forEach(v -> out.add(v.asText()));
        return out;
    }
}
