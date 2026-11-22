package com.weshape.backend.report;

import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.calc.Scoring.Criterion;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.Ranking.Left;
import com.weshape.backend.report.Ranking.Result;
import com.weshape.backend.report.Ranking.Scored;

import java.util.List;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * "How the options were ranked", as page 3 of the sample report: the criteria with the weights of the person's
 * priority and their scales, then each option's score as a bar split by criterion (docs/decisions/2026-11-22-ranking.md).
 */
public final class RankingPage {

    /** A colour per criterion, in the order of {@link Criterion}. */
    static final String[] COLOURS = {"#1E3A6E", "#2E8B57", "#E0A33B", "#5B8DB8", "#9C6BB0", "#C0432B", "#8BB174", "#8A94A6"};

    private final Result r;
    private final Scoring scoring;
    private final ReportFormat f;
    private final CountryTable table;

    public RankingPage(Result result, Scoring scoring, ReportFormat format, CountryTable table) {
        this.r = result;
        this.scoring = scoring;
        this.f = format;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>How the options were ranked</h1>");
        b.append("<p class=\"sub\">").append(esc("Each option is scored 0–100 on eight criteria. The weights depend on "
                + "the priority you chose: " + priorityName(r.priority()).toLowerCase() + ".")).append("</p>");

        b.append("<table class=\"data\"><thead><tr><th>Criterion</th><th class=\"r\">Weight</th><th>What it measures</th>")
                .append("<th>Scale</th></tr></thead><tbody>");
        for (Criterion c : Criterion.values()) {
            Double w = r.weights().get(c);
            b.append("<tr><td><span class=\"key\" style=\"background-color:").append(COLOURS[c.ordinal()])
                    .append("\">&#160;</span> ").append(esc(name(c))).append("</td><td class=\"r\">")
                    .append(w == null ? "–" : f.whole(w * 100) + "%").append("</td><td>").append(esc(measures(c)))
                    .append("</td><td>").append(esc(scale(c))).append("</td></tr>");
        }
        b.append("</tbody></table>");

        List<Scored> all = r.scored();
        b.append("<h2>Fit score of each option, by criterion</h2>");
        if (all.isEmpty()) {
            b.append("<div class=\"box\"><b>").append(esc("No option could be ranked: see why below.")).append("</b></div>");
        } else {
            b.append("<table class=\"rank\">");
            for (Scored s : all) bar(b, s, r.addOns().contains(s));
            b.append("</table>");
            b.append("<p class=\"small\">").append(esc("Fit labels: 80 and above excellent, 65–79 good, 50–64 possible, "
                    + "below 50 weak. An add-on covers less than " + pct(Ranking.share01(scoring.limit(Scoring.Limit.COVERAGE_MIN_SHARE)))
                    + " of the demand it targets: it can go with a main option, not replace it.")).append("</p>");
        }
        if (!r.notRecommended().isEmpty() || !r.needsPrice().isEmpty()) {
            b.append("<h2>Not ranked</h2><table class=\"data\"><thead><tr><th>Option</th><th>Status</th><th>Why</th>")
                    .append("</tr></thead><tbody>");
            for (Left l : r.notRecommended()) left(b, l, "Not recommended");
            for (Left l : r.needsPrice()) left(b, l, "Needs a price");
            b.append("</tbody></table>");
        }
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    private void bar(StringBuilder b, Scored s, boolean addOn) {
        b.append("<tr><td class=\"rname\">").append(esc(s.candidate().name()));
        if (addOn) b.append(" <span class=\"why\">(add-on)</span>");
        b.append("</td><td class=\"rbar\"><table class=\"stack\"><tr>");
        double used = 0;
        for (Criterion c : Criterion.values()) {
            double p = s.points().getOrDefault(c, 0.0);
            if (p < 0.05) continue;
            used += p;
            b.append("<td style=\"width:").append(String.format(java.util.Locale.ROOT, "%.2f", p))
                    .append("%;background-color:").append(COLOURS[c.ordinal()]).append("\"></td>");
        }
        if (used < 99.95) {
            b.append("<td style=\"width:").append(String.format(java.util.Locale.ROOT, "%.2f", 100 - used)).append("%\"></td>");
        }
        b.append("</tr></table></td><td class=\"rscore\">").append(f.number(s.score(), 1)).append("<br/><span class=\"why\">")
                .append(esc(s.label())).append("</span></td></tr>");
    }

    private static void left(StringBuilder b, Left l, String status) {
        b.append("<tr><td>").append(esc(l.name())).append("</td><td class=\"res\"><span class=\"")
                .append("Not recommended".equals(status) ? "bad" : "maybe").append("\">").append(esc(status))
                .append("</span></td><td>").append(esc(l.reason())).append("</td></tr>");
    }

    static String priorityName(Scoring.Priority p) {
        return switch (p) {
            case UPFRONT -> "Lower upfront cost";
            case RUNNING -> "Lower running costs";
            case ENVIRONMENT -> "Lower environmental impact";
            case RELIABLE -> "Reliable supply";
            case BALANCED -> "Balanced";
        };
    }

    static String name(Criterion c) {
        return switch (c) {
            case PAYBACK -> "Payback time";
            case SAVINGS -> "Annual savings";
            case COVERAGE -> "Share of demand covered";
            case UPFRONT -> "Upfront cost";
            case MAINTENANCE -> "Maintenance effort";
            case ENVIRONMENT -> "Environmental benefit";
            case RELIABILITY -> "Reliability";
            case SITE_FIT -> "Site fit";
        };
    }

    private String measures(Criterion c) {
        return switch (c) {
            case PAYBACK -> "Payback, central case";
            case SAVINGS -> "First year's saving as a share of the " + f.money(ReportFormat.rounded(r.billsYear()))
                    + " you pay a year";
            case COVERAGE -> "Share of the demand the option targets that it covers";
            case UPFRONT -> "Equipment price, central case";
            case MAINTENANCE -> "Upkeep tier (our estimate)";
            case ENVIRONMENT -> "Share of your energy’s CO₂ it avoids";
            case RELIABILITY -> "Hours a day it serves on its own (our estimate)";
            case SITE_FIT -> "Fit of the space and ownership (our estimate)";
        };
    }

    private String scale(Criterion c) {
        Scoring.Reference ref = scoring.references().get(c);
        return switch (c) {
            case PAYBACK -> f.whole(ref.best()) + " years → 100, " + f.whole(ref.worst()) + " years → 0";
            case SAVINGS, COVERAGE, ENVIRONMENT -> pct(ref.best()) + " → 100, " + pct(ref.worst()) + " → 0";
            case UPFRONT -> money(ref.best()) + " → 100, " + money(ref.worst()) + " → 0 (log scale)";
            case MAINTENANCE -> "yearly check only → 100, daily work → 0";
            case RELIABILITY -> f.whole(ref.best()) + " h a day → 100, " + f.whole(ref.worst()) + " h → 0";
            case SITE_FIT -> "twice the space needed and your own → 100, does not fit → 0";
        };
    }

    /** An amount of the expert's scale in euros, in the person's currency ("about"), or in euros without a rate. */
    private String money(double eur) {
        return InstalledPrice.convert(Range.exactly(eur), "EUR", f.currencyCode(), table)
                .map(v -> "about " + f.money(ReportFormat.rounded(v.typical())))
                .orElse("€" + f.whole(eur));
    }

    private String pct(double share) {
        return f.whole(share * 100) + "%";
    }

    List<String> notes() {
        return List.of(
                "Points: each criterion gives 0–100 points between the expert’s best and worst values, in proportion "
                        + "(the price on a log scale); the score is the sum of the points × the weights of your priority "
                        + "(the expert’s weights). The bar shows what each criterion added.",
                "Our own estimates, to be confirmed by the expert: upkeep (balcony solar 0, rooftop solar and batteries "
                        + "10, heat pump 15, solar water heater 20, small wind 40, small water turbine 50, pellet boiler 60, "
                        + "log boiler 85, biogas 90); the hours a day an option serves on its own (solar without a battery 9, "
                        + "with a battery, heat, boilers, water heaters with a tank and biogas 23, wind 12); site fit (twice "
                        + "the space needed 100, enough 75, not sure or tight 40).",
                "Not recommended (the expert’s limits): no payback within " + f.whole(scoring.limit(Scoring.Limit.PAYBACK_MAX_YEARS))
                        + " years, or a saving under " + pct(Ranking.share01(scoring.limit(Scoring.Limit.SAVINGS_MIN_SHARE)))
                        + " of your bills. Options whose price, or your fuel’s price, is not known are not ranked; installation is not in the prices "
                        + "(" + Installers.SOON_SHORT + ").",
                "Rooftop solar and a solar water heater may share the same roof: each is scored as if it had the roof; "
                        + "together they need both areas.");
    }
}
