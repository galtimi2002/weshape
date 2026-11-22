package com.weshape.backend.report;

import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.report.Sensitivity.Confidence;
import com.weshape.backend.report.Sensitivity.Row;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * "Sensitivity: how robust are the results?", as in the sample report (docs/decisions/2026-11-22-sensitivity.md):
 * the payback when energy prices change, whether the ranking holds, what would change the result, and how sure
 * each option's figures are.
 */
public final class SensitivityPage {

    private final Sensitivity.Result s;
    private final Ranking.Result r;
    private final ReportFormat f;

    public SensitivityPage(Sensitivity.Result sensitivity, Ranking.Result ranking, ReportFormat format) {
        this.s = sensitivity;
        this.r = ranking;
        this.f = format;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Sensitivity: how robust are the results?</h1>");
        b.append("<p class=\"sub\">").append(esc("What happens to the first option, and to the payback of every ranked "
                + "option, when the main assumptions change.")).append("</p>");
        if (s.payback().isEmpty()) {
            b.append("<div class=\"box\"><b>").append(esc("No option could be ranked, so there is nothing to test here. "
                    + "The pages before say why for each option.")).append("</b></div>");
        } else {
            b.append("<h2>Payback when energy prices change (years)</h2>");
            table(b, s.payback());
            b.append("<p class=\"small\">").append(esc("The change applies to the energy each option saves: electricity "
                    + "for solar, the fuel it replaces for heating and hot water. Equipment prices stay the same. "
                    + "“20+” means it does not pay back within 20 years.")).append("</p>");
        }
        if (!s.fuelOnly().isEmpty()) {
            b.append("<h2>Heating: when only the fuel you use today changes (years)</h2>");
            table(b, s.fuelOnly());
            b.append("<p class=\"small\">").append(esc("Here only the price of what you heat with today changes; what "
                    + "the new system uses stays the same. This decides most whether a heating option pays.")).append("</p>");
        }
        List<String> holds = holds();
        if (!holds.isEmpty()) {
            b.append("<h2>Does the ranking hold?</h2><ul class=\"find\">");
            for (String h : holds) b.append("<li>").append(esc(h)).append("</li>");
            b.append("</ul>");
        }
        b.append("<h2>What would change the result</h2><ul class=\"find\">");
        for (String c : changes()) b.append("<li>").append(esc(c)).append("</li>");
        b.append("</ul>");
        if (!s.confidence().isEmpty()) {
            b.append("<h2>Confidence by option</h2><table class=\"data\"><thead><tr><th>Option</th>")
                    .append("<th>Yield and resource</th><th>Economics</th><th>Overall</th><th>Main uncertainty</th>")
                    .append("</tr></thead><tbody>");
            for (Confidence c : s.confidence()) {
                b.append("<tr><td>").append(esc(c.name())).append("</td><td>").append(esc(c.resource()))
                        .append("</td><td>").append(esc(c.economics())).append("</td><td><b>").append(esc(c.overall()))
                        .append("</b></td><td>").append(esc(c.why())).append("</td></tr>");
            }
            b.append("</tbody></table>");
        }
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    private void table(StringBuilder b, List<Row> rows) {
        b.append("<table class=\"data\"><thead><tr><th>Option</th>");
        for (double k : Sensitivity.STEPS) {
            b.append("<th class=\"r\">").append(k == 0 ? "Today’s prices" : esc(step(k))).append("</th>");
        }
        b.append("</tr></thead><tbody>");
        for (Row row : rows) {
            b.append("<tr><td>").append(esc(row.name())).append("</td>");
            for (int i = 0; i < row.years().length; i++) {
                String v = years(row.years()[i]);
                b.append("<td class=\"r\">").append(Sensitivity.STEPS[i] == 0 ? "<b>" + esc(v) + "</b>" : esc(v)).append("</td>");
            }
            b.append("</tr>");
        }
        b.append("</tbody></table>");
    }

    static String step(double k) {
        return (k < 0 ? "−" : "+") + Math.round(Math.abs(k) * 100) + "%";
    }

    String years(Double y) {
        return y == null ? Payback.YEARS + "+" : f.number(y, 1);
    }

    /** "Does the ranking hold?": the first option under changed weights, the widest spread of payback. */
    List<String> holds() {
        List<String> out = new ArrayList<>();
        Sensitivity.Weights w = s.weights();
        if (w.first() != null) {
            if (w.changes().isEmpty()) {
                String text = w.first() + " stays first even when any weight counts "
                        + Math.round(Sensitivity.WEIGHT_CHANGE * 100) + "% more or less";
                Row row = row(w.first());
                Double low = row == null ? null : row.years()[0];
                out.add(text + (low == null ? "." : ", and it still pays back in about " + f.number(low, 1)
                        + " years if energy prices fall " + Math.round(-Sensitivity.STEPS[0] * 100) + "%."));
            } else {
                out.add(w.first() + " is first, but the order is close:");
                out.addAll(w.changes());
            }
        }
        Row widest = null;
        double spread = -1;
        for (Row row : s.payback()) {
            Double hi = row.years()[0];
            Double lo = row.years()[row.years().length - 1];
            if (lo == null) continue;
            double d = (hi == null ? Payback.YEARS : hi) - lo;
            if (d > spread) {
                spread = d;
                widest = row;
            }
        }
        if (widest != null && s.payback().size() > 1) {
            Double hi = widest.years()[0];
            out.add(widest.name() + " has the widest spread: payback from " + f.number(widest.years()[widest.years().length - 1], 1)
                    + " to " + (hi == null ? "more than " + Payback.YEARS : f.number(hi, 1)) + " years. It depends most on "
                    + "the price of energy over the years.");
        }
        return out;
    }

    /** "What would change the result". */
    List<String> changes() {
        List<String> out = new ArrayList<>();
        String first = s.weights().first();
        // Grouped by the option that would come first: one sentence each.
        Map<String, List<String>> byWinner = new java.util.LinkedHashMap<>();
        for (Map.Entry<Scoring.Priority, String> e : s.others().entrySet()) {
            if (first != null && e.getValue() != null && !e.getValue().equals(first)) {
                byWinner.computeIfAbsent(e.getValue(), k -> new ArrayList<>())
                        .add("“" + RankingPage.priorityName(e.getKey()).toLowerCase() + "”");
            }
        }
        for (Map.Entry<String, List<String>> e : byWinner.entrySet()) {
            String which = e.getValue().size() == s.others().size()
                    ? "any priority other than “" + RankingPage.priorityName(r.priority()).toLowerCase() + "”"
                    : String.join(" or ", e.getValue()) + " as your priority";
            out.add("If you choose " + which + ", " + e.getKey() + " moves to first place.");
        }
        if (first != null && out.isEmpty() && !s.others().isEmpty()) {
            out.add(first + " also comes first under every other priority.");
        }
        int last = Sensitivity.STEPS.length - 1;
        for (Row row : s.fuelOnly()) {
            Row now = row;
            Double central = now.years()[Sensitivity.STEPS.length / 2];
            Double dearer = now.years()[last];
            if (central == null && dearer != null) {
                out.add("If what you heat with today became " + Math.round(Sensitivity.STEPS[last] * 100) + "% dearer, "
                        + row.name().toLowerCase() + " would pay back in about " + f.number(dearer, 1) + " years.");
            }
        }
        if (!r.needsPrice().isEmpty()) {
            out.add("Some options could not be ranked because a price is missing (" + String.join(", ",
                    r.needsPrice().stream().map(Ranking.Left::name).toList()).toLowerCase() + "); with a price they "
                    + "may change the order.");
        }
        out.add("If you ask a company for a quote, the equipment ranges narrow to real prices and installation can be "
                + "included. " + Installers.SOON);
        return out;
    }

    private Row row(String name) {
        for (Row row : s.payback()) if (row.name().equals(name)) return row;
        return null;
    }

    List<String> notes() {
        return List.of(
                "Energy prices: every option’s first-year saving is changed by the same share, "
                        + step(Sensitivity.STEPS[0]) + " to " + step(Sensitivity.STEPS[Sensitivity.STEPS.length - 1])
                        + "; from there prices still rise " + Math.round(Payback.PRICE_GROWTH * 100) + "% a year, solar "
                        + "panels still lose a little each year, and parts bought again (inverter, battery, heat pump) "
                        + "are still counted, as on the option pages.",
                "Weights: each of the eight weights of your priority counts " + Math.round(Sensitivity.WEIGHT_CHANGE * 100)
                        + "% more, then " + Math.round(Sensitivity.WEIGHT_CHANGE * 100) + "% less, and the weights are "
                        + "scaled back to 100%; we check whether the first option changes. The other priorities use "
                        + "the expert’s weights for them.",
                "Confidence (our judgement): yield and resource are high where they come from data at your place "
                        + "(PVGIS for the sun, your bills for heat) and medium from maps or typical figures (wind); "
                        + "economics are medium on researched shop prices and low on our own estimates or a battery; "
                        + "overall is the lower of the two.");
    }
}
