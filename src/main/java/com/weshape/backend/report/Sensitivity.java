package com.weshape.backend.report;

import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.calc.Scoring.Criterion;
import com.weshape.backend.report.Ranking.Candidate;
import com.weshape.backend.report.Ranking.Scored;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How robust the results are, as the sensitivity page of the sample report (docs/decisions/2026-11-22-sensitivity.md):
 * <ul>
 *   <li>the payback of every scored option when all energy prices are 40% and 20% lower or higher;</li>
 *   <li>for the heating options (heat pumps, boilers) also when only the fuel they replace changes, as that
 *       decides most whether they pay;</li>
 *   <li>whether the first option stays first when each weight counts 20% more or less, and which option comes
 *       first under each other priority;</li>
 *   <li>how sure each figure is: the resource data and the price basis, with the main uncertainty.</li>
 * </ul>
 */
public final class Sensitivity {

    /** Energy price changes, as shares. */
    public static final double[] STEPS = {-0.4, -0.2, 0, 0.2, 0.4};
    /** How much a weight is moved for the ranking check. */
    public static final double WEIGHT_CHANGE = 0.2;

    /** @param years the payback at each of {@link #STEPS}; null when it does not pay back within 20 years */
    public record Row(String name, Double[] years) {
    }

    /** @param changes "If upfront cost counted 20% more, … would come first", empty when the first stays first */
    public record Weights(String first, List<String> changes) {
    }

    public record Confidence(String name, String resource, String economics, String overall, String why) {
    }

    /**
     * @param fuelOnly the heating options when only the fuel they replace changes
     * @param others   the option first under each other priority
     */
    public record Result(List<Row> payback, List<Row> fuelOnly, Weights weights, Map<Scoring.Priority, String> others,
                         List<Confidence> confidence) {
    }

    private Sensitivity() {
    }

    public static Result of(Ranking.Result r, Scoring scoring) {
        List<Row> payback = new ArrayList<>();
        for (Scored s : r.scored()) payback.add(new Row(s.candidate().name(), steps(s.candidate(), false)));
        List<Row> fuelOnly = new ArrayList<>();
        for (Candidate c : r.candidates()) {
            if (c.cash().todayCost() != null) fuelOnly.add(new Row(c.name(), steps(c, true)));
        }
        List<Scored> main = r.ranked().isEmpty() ? r.addOns() : r.ranked();
        Weights weights = weights(main, r, scoring);
        Map<Scoring.Priority, String> others = new EnumMap<>(Scoring.Priority.class);
        if (!main.isEmpty()) {
            for (Scoring.Priority p : Scoring.Priority.values()) {
                if (p == r.priority()) continue;
                others.put(p, first(main, scoring.weights().get(p), scoring));
            }
        }
        List<Confidence> confidence = new ArrayList<>();
        for (Scored s : r.scored()) confidence.add(confidence(s.candidate()));
        return new Result(List.copyOf(payback), List.copyOf(fuelOnly), weights, others, List.copyOf(confidence));
    }

    /** The central payback at each price step; {@code fuelOnly}: only what the heating option replaces changes. */
    static Double[] steps(Candidate c, boolean fuelOnly) {
        Double[] out = new Double[STEPS.length];
        for (int i = 0; i < STEPS.length; i++) {
            double k = STEPS[i];
            double saving = fuelOnly
                    ? c.cash().todayCost() * (1 + k) - (c.cash().todayCost() - c.savingFirstYear())
                    : c.savingFirstYear() * (1 + k);
            out[i] = saving > 0 ? Payback.years(c.price().typical(), saving, c.cash().degradation(), c.cash().replaceYear(),
                    c.cash().replaceCost()) : null;
        }
        return out;
    }

    static Weights weights(List<Scored> main, Ranking.Result r, Scoring scoring) {
        if (main.isEmpty()) return new Weights(null, List.of());
        String first = main.get(0).candidate().name();
        List<String> changes = new ArrayList<>();
        for (Criterion c : Criterion.values()) {
            for (int sign : new int[]{1, -1}) {
                Map<Criterion, Double> w = new EnumMap<>(r.weights());
                w.put(c, w.getOrDefault(c, 0.0) * (1 + sign * WEIGHT_CHANGE));
                double sum = w.values().stream().mapToDouble(Double::doubleValue).sum();
                w.replaceAll((k, v) -> v / sum);
                String top = first(main, w, scoring);
                if (!top.equals(first)) {
                    changes.add("If " + RankingPage.name(c).toLowerCase() + " counted " + Math.round(WEIGHT_CHANGE * 100)
                            + "% " + (sign > 0 ? "more" : "less") + ", " + top + " would come first.");
                }
            }
        }
        return new Weights(first, List.copyOf(changes));
    }

    /** The option with the highest score under the given weights. */
    static String first(List<Scored> options, Map<Criterion, Double> weights, Scoring scoring) {
        String best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Scored s : options) {
            double total = 0;
            for (Map.Entry<Criterion, Double> w : weights.entrySet()) {
                Double v = s.values().get(w.getKey());
                if (v != null) total += w.getValue() * scoring.points(w.getKey(), v);
            }
            if (total > bestScore + 1e-9) {
                bestScore = total;
                best = s.candidate().name();
            }
        }
        return best;
    }

    /**
     * Fixed rules [Judgement, WeShape]: the resource is high where it comes from measured data at the place (PVGIS
     * for the sun, the person's bills for heat), medium from a map read at a height or typical figures (wind, manure);
     * the economics are medium on researched shop prices, low on our own estimates or a battery; overall the lower.
     */
    static Confidence confidence(Candidate c) {
        String n = c.name();
        String resource, economics, why;
        if (n.startsWith("Rooftop solar") && n.contains("kWh battery")) {
            resource = "High";
            economics = "Low";
            why = "The battery's price and how much of it you use each day";
        } else if (n.startsWith("Rooftop solar")) {
            resource = "High";
            economics = "Medium";
            why = "How much of the solar power you use at home";
        } else if (n.startsWith("Balcony solar")) {
            resource = "High";
            economics = "Medium";
            why = "How much electricity you use while the sun shines";
        } else if (n.startsWith("Solar water heater")) {
            resource = "High";
            economics = "Medium";
            why = "Hot water use, worked out from the number of people";
        } else if (n.contains("heat pump")) {
            resource = "High";
            economics = "Medium";
            why = "The heat pump's efficiency in your house (radiators or floor heating)";
        } else if (n.contains("boiler")) {
            resource = "High";
            economics = "Medium";
            why = "The price of wood or pellets where you live";
        } else if (n.startsWith("Small wind")) {
            resource = "Medium";
            economics = "Low";
            why = "The wind at your spot (measure it for a year first) and the price (our estimate)";
        } else {
            resource = "Medium";
            economics = "Low";
            why = "How much gas it gives in cold months";
        }
        String overall = rank(resource) <= rank(economics) ? resource : economics;
        return new Confidence(n, resource, economics, overall, why);
    }

    private static int rank(String level) {
        return switch (level) {
            case "Low" -> 0;
            case "Medium" -> 1;
            default -> 2;
        };
    }
}
