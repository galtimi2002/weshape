package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.Scoring.Criterion;
import com.weshape.backend.report.Ranking.Candidate;
import com.weshape.backend.report.Ranking.Left;
import com.weshape.backend.report.Ranking.Options;
import com.weshape.backend.report.Ranking.Result;
import com.weshape.backend.report.Ranking.Scored;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/**
 * Page 1, the summary, as page 1 of the sample report (docs/decisions/2026-11-22-summary.md): the person's
 * priority, the recommended option (or the best add-on when no main option came out), the ranked options,
 * what is not recommended or does not apply and why, key findings, and what was missing.
 */
public final class SummaryPage {

    private final Result r;
    private final Options o;
    private final JsonNode a;
    private final Baseline.Result base;
    private final ReportFormat f;
    private final Resources.Found found;
    private final double[] monthlyMeanC;

    public SummaryPage(Result ranking, Options options, JsonNode answers, Baseline.Result baseline, ReportFormat format,
                       Resources.Found found, double[] monthlyMeanC) {
        this.r = ranking;
        this.o = options;
        this.a = answers;
        this.base = baseline;
        this.f = format;
        this.found = found;
        this.monthlyMeanC = monthlyMeanC;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Energy assessment report</h1>");
        String home = home();
        if (!home.isEmpty()) b.append("<p class=\"sub\">").append(esc(home)).append("</p>");
        intro(b);
        recommended(b);
        ranked(b);
        notRanked(b);
        findings(b);
        missing(b);
        return b.toString();
    }

    // ------------------------------------------------------------------ top

    private String home() {
        List<String> parts = new ArrayList<>();
        int people = a.path("people").asInt(0);
        if (people > 0) parts.add(people + "-person household");
        String own = switch (a.path("ownership").asText("")) {
            case "own" -> "owner-occupied";
            case "rent" -> "rented";
            case "shared" -> "shared";
            case "building" -> "being built or bought:";
            default -> "";
        };
        String type = switch (a.path("type").asText("")) {
            case "house" -> "house";
            case "flat" -> "flat";
            default -> "";
        };
        StringBuilder h = new StringBuilder((own + " " + type).trim());
        double area = a.path("area").asDouble(0);
        if (area > 0) h.append(h.isEmpty() ? "" : ", ").append("about ").append(f.area(area));
        String era = switch (a.path("era").asText("")) {
            case "before1960" -> "built before 1960";
            case "from1960" -> "built 1960–1990";
            case "from1990" -> "built 1990–2010";
            case "from2010" -> "built after 2010";
            default -> "";
        };
        if (!era.isEmpty()) h.append(h.isEmpty() ? "" : ", ").append(era);
        if (!h.isEmpty()) parts.add(h.toString());
        return String.join(" · ", parts);
    }

    private void intro(StringBuilder b) {
        Map.Entry<Criterion, Double> top = r.weights().entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
        String text = "Your priority: " + RankingPage.priorityName(r.priority()).toLowerCase() + ". The options are ranked "
                + "on eight criteria" + (top == null ? "" : "; " + RankingPage.name(top.getKey()).toLowerCase()
                + " carries the largest weight (" + f.whole(top.getValue() * 100) + "%)") + ". Every figure is an "
                + "estimate shown as a range; prices are typical ranges for the equipment only, from European shops, before grants (sellers differ); installation is not included (" + Installers.SOON_SHORT + "). How the options were "
                + "ranked is on page 3.";
        b.append("<div class=\"lead\">").append(esc(text)).append("</div>");
    }

    private void recommended(StringBuilder b) {
        Scored best = r.ranked().isEmpty() ? (r.addOns().isEmpty() ? null : r.addOns().get(0)) : r.ranked().get(0);
        if (best == null) {
            b.append("<div class=\"box\"><b>").append(esc("No option can be recommended at the moment: see why below."))
                    .append("</b></div>");
            return;
        }
        boolean addOn = r.ranked().isEmpty();
        Candidate c = best.candidate();
        b.append("<div class=\"rec\"><span class=\"fl\">").append(addOn ? "A GOOD START · ADD-ON" : "RECOMMENDED · RANK 1")
                .append("</span><div class=\"recname\">").append(esc(c.name())).append("</div><p class=\"small\">")
                .append(esc("Fit score " + f.whole(best.score()) + " / 100 (" + best.label() + ") · saves about "
                        + f.mass(c.co2SavedKg()) + " of CO₂ a year")).append("</p>");
        if (addOn) {
            b.append("<p class=\"small\">").append(esc("No main option came out for this home (see below); this one "
                    + "covers only part of what you use, but it is the best way to start.")).append("</p>");
        }
        b.append("<table class=\"kpi\"><tr>");
        Ranking.PerUnit u = c.perUnit();
        if (u != null) {
            kpi(b, "Total price = price per " + u.unit() + " × installed capacity", f.moneyRange(c.price().low(), c.price().high()),
                    f.moneyRange(u.price().low(), u.price().high()) + "/" + u.unit() + " × " + f.number(u.size(), 1) + NBSP
                            + u.unit() + " (central " + f.money(ReportFormat.rounded(c.price().typical())) + ")");
        } else {
            kpi(b, Installers.PRICE, f.moneyRange(c.price().low(), c.price().high()),
                    "central " + f.money(ReportFormat.rounded(c.price().typical())));
        }
        kpi(b, "Saves a year", c.savingRange() == null ? "–" : range(c.savingRange()),
                "central " + f.money(ReportFormat.rounded(c.savingFirstYear())));
        kpi(b, "Pays back in", c.paybackYears() == null ? "–" : f.number(c.paybackYears(), 1) + " years",
                c.paybackRange() == null ? "" : "range " + years(c.paybackRange()));
        kpi(b, "Money after 20 years", c.netCash20() == null ? "–"
                : (c.netCash20() < 0 ? "−" : "") + f.money(ReportFormat.rounded(Math.abs(c.netCash20()))), "central case");
        b.append("</tr></table>");
        String what = u == null ? "" : "Note: the price per " + u.unit() + " is the equipment price for each "
                + ("kWp".equals(u.unit()) ? "kilowatt-peak of panel capacity" : "kilowatt of turbine capacity")
                + "; multiplied by the installed capacity (" + f.number(u.size(), 1) + NBSP + u.unit()
                + ") it gives the total price. ";
        b.append("<p class=\"small\">").append(esc(what + "Equipment only, installation not included. "
                + Installers.TYPICAL)).append("</p></div>");
    }

    private void kpi(StringBuilder b, String label, String value, String note) {
        b.append("<td><span class=\"fl\">").append(esc(label)).append("</span><div class=\"kv\">").append(esc(value))
                .append("</div><span class=\"why\">").append(esc(note)).append("</span></td>");
    }

    // ------------------------------------------------------------------ tables

    private void ranked(StringBuilder b) {
        List<Scored> all = r.scored();
        if (all.isEmpty()) return;
        b.append("<h2>Ranked options</h2><table class=\"data\"><thead><tr><th>#</th><th>Option</th>")
                .append("<th class=\"r\">Typical price</th><th class=\"r\">Saves a year</th>")
                .append("<th class=\"r\">Payback (range)</th><th class=\"r\">20-yr net cash</th>")
                .append("<th class=\"r\">CO₂ saved a year</th><th class=\"r\">Score</th></tr></thead><tbody>");
        int i = 0;
        for (Scored s : all) {
            Candidate c = s.candidate();
            boolean addOn = r.addOns().contains(s);
            // Add-ons go on counting: the option pages carry the same numbers (Gál Timea, 2026-11-22).
            b.append("<tr><td>").append(++i).append("</td><td>").append(esc(c.name()));
            if (addOn) b.append(" <span class=\"why\">(add-on)</span>");
            b.append("</td><td class=\"r\">").append(esc(f.moneyRange(c.price().low(), c.price().high())))
                    .append("</td><td class=\"r\">").append(esc(c.savingRange() == null ? "–" : range(c.savingRange())))
                    .append("</td><td class=\"r\">").append(esc(c.paybackYears() == null ? "–"
                            : f.number(c.paybackYears(), 1) + (c.paybackRange() == null ? "" : " (" + years(c.paybackRange()) + ")")))
                    .append("</td><td class=\"r\">").append(esc(c.netCash20() == null ? "–"
                            : (c.netCash20() < 0 ? "−" : "") + f.money(ReportFormat.rounded(Math.abs(c.netCash20())))))
                    .append("</td><td class=\"r\">").append(esc(f.mass(c.co2SavedKg())))
                    .append("</td><td class=\"r\"><b>").append(f.number(s.score(), 1)).append("</b></td></tr>");
        }
        b.append("</tbody></table><p class=\"small\">").append(esc("Saves a year: the first year, at your own prices. "
                + "20-yr net cash: all the savings over 20 years minus the price and anything bought again, not discounted. "
                + "An add-on covers less than a quarter of what it targets: it goes with a main option."))
                .append("</p>");
    }

    private void notRanked(StringBuilder b) {
        List<String[]> rows = new ArrayList<>();
        for (Left l : r.notRecommended()) rows.add(new String[]{l.name(), "Not recommended", l.reason(), "bad"});
        for (Left l : r.needsPrice()) rows.add(new String[]{l.name(), "Needs a price", l.reason(), "maybe"});
        for (Left l : notApplicable()) rows.add(new String[]{l.name(), "Does not apply", l.reason(), "grey"});
        if (rows.isEmpty()) return;
        b.append("<h2>Not recommended or does not apply</h2><table class=\"data\"><thead><tr><th>Option</th>")
                .append("<th>Status</th><th>Why</th></tr></thead><tbody>");
        for (String[] row : rows) {
            b.append("<tr><td>").append(esc(row[0])).append("</td><td class=\"res\"><span class=\"").append(row[3])
                    .append("\">").append(esc(row[1])).append("</span></td><td>").append(esc(row[2])).append("</td></tr>");
        }
        b.append("</tbody></table>");
    }

    /** The options that could not be offered at this home, with the reason (the same as on their own pages). */
    List<Left> notApplicable() {
        List<Left> out = new ArrayList<>();
        if (o.rooftop() != null) {
            String why = switch (o.rooftop().status()) {
                case NO_ROOF -> "no roof among the free spaces you gave";
                case ROOF_KEPT_FREE -> "you want the roof kept free";
                case ROOF_TOO_SMALL -> "the free part of the roof is too small";
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NO_ELECTRICITY -> "no electricity use to compare with";
                case NO_SOLAR_DATA -> "the solar data was not available";
                case SHOWN -> null;
            };
            if (why != null) out.add(new Left("Rooftop solar", why));
        }
        if (o.balcony() != null) {
            String why = switch (o.balcony().status()) {
                case NO_BALCONY -> null; // not offered: no balcony or wall given
                case NOT_DRAWN -> "the balcony was not drawn on the building";
                case NO_ELECTRICITY -> "no electricity use to compare with";
                case NO_SOLAR_DATA -> "the solar data for an upright panel was not available";
                case SHOWN -> null;
            };
            if (why != null) out.add(new Left("Balcony solar", why));
        }
        if (o.water() != null) {
            String why = switch (o.water().status()) {
                case NO_HOT_WATER -> null;
                case ALREADY_HAS -> "you already have one";
                case NO_PEOPLE -> "the number of people living there is not known";
                case NO_PLACE -> "no roof or ground free for the collectors";
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NOTHING_TO_REPLACE -> "your bills do not show what heats the water";
                case NO_SOLAR_DATA -> "the solar data was not available";
                case SHOWN -> null;
            };
            if (why != null) out.add(new Left("Solar water heater", why));
        }
        if (o.heatPump() != null) {
            String why = switch (o.heatPump().status()) {
                case NO_HEATING -> null;
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NOTHING_TO_REPLACE -> "your bills do not show the heating apart";
                case NO_CLIMATE -> "the climate of this place was not available";
                case HOT_ZONE -> "there is hardly any heating season here";
                case SHOWN -> null;
            };
            if (why != null) out.add(new Left("Heat pump", why));
        }
        if (o.boilers() != null) {
            String why = switch (o.boilers().status()) {
                case NO_HEATING -> null;
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NOT_A_HOUSE -> "it is for a house, not a flat";
                case NO_GARDEN -> "it suits a house with a garden or land, in a village or on its edge";
                case NO_CLIMATE -> "the climate of this place was not available";
                case HOT_ZONE -> "there is hardly any heating season here";
                case NOTHING_TO_REPLACE -> "your bills do not show the heating apart";
                case LOW_DEMAND -> "your home uses under 15,000 kWh of heat a year, where a heat pump is simpler";
                case SHOWN -> null;
            };
            if (why != null) out.add(new Left("Wood or pellet boiler", why));
        }
        if (o.other() != null) {
            String wind = switch (o.other().wind().status()) {
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NO_WIND_DATA -> "there was no wind data for this place";
                case TOO_LITTLE_WIND -> "too little wind at a 20 m tower here";
                case NO_LAND -> "it needs open land of about an acre";
                case NO_ROOM -> "no free spot on the plot is far enough from its sides, for a 5 kW or a 1 kW turbine";
                case SHELTERED -> "buildings or trees within 150 m are too tall for the turbine's tower";
                case SHOWN -> null;
            };
            if (wind != null) out.add(new Left("Small wind turbine", wind));
            // Always said: people often ask about a turbine on the roof (Gál Timea, 2026-12-03).
            out.add(new Left("Wind turbine on the roof", "on and between buildings the wind is too slow and stirred up"));
            if (o.other().hydro().status() != OtherOptions.HydroStatus.SHOWN) {
                out.add(new Left("Small water turbine", o.other().hydro().status() == OtherOptions.HydroStatus.NOT_OWNER
                        ? "it needs the owner's agreement, and the home is rented or shared"
                        : "no stream close enough with enough drop and water"));
            }
            String bio = switch (o.other().biogas().status()) {
                case NOT_OWNER -> "it needs the owner's agreement, and the home is rented or shared";
                case NO_COOKING -> null;
                case NOT_ENOUGH_MANURE -> "it needs at least 20 kg of manure a day (3–5 cattle or 8–12 pigs)";
                case SHOWN -> null;
            };
            if (bio != null) out.add(new Left("Biogas from manure", bio));
        }
        return out;
    }

    // ------------------------------------------------------------------ findings

    List<String> findings() {
        List<String> out = new ArrayList<>();
        List<Scored> all = r.scored();
        Optional<Scored> cheapest = all.stream().min(Comparator.comparingDouble((Scored s) -> s.candidate().price().typical()));
        cheapest.ifPresent(s -> out.add(s.candidate().name() + " is the cheapest way to start: about "
                + f.money(ReportFormat.rounded(s.candidate().price().typical())) + (s.candidate().paybackYears() == null ? ""
                : ", paying back in about " + f.number(s.candidate().paybackYears(), 1) + " years") + "."));
        Optional<Scored> saver = all.stream().max(Comparator.comparingDouble((Scored s) -> s.candidate().savingFirstYear()));
        saver.filter(s -> cheapest.isEmpty() || s != cheapest.get()).ifPresent(s -> out.add(s.candidate().name()
                + " saves the most: about " + f.money(ReportFormat.rounded(s.candidate().savingFirstYear())) + " a year"
                + (r.billsYear() > 0 ? ", " + f.whole(100 * s.candidate().savingFirstYear() / r.billsYear()) + "% of your bills" : "")
                + "."));
        battery().ifPresent(out::add);
        heating().ifPresent(out::add);
        return out;
    }

    private Optional<String> battery() {
        Candidate with = null, without = null;
        List<Candidate> roof = new ArrayList<>();
        r.scored().forEach(s -> roof.add(s.candidate()));
        for (Candidate c : roof) {
            if (c.name().startsWith("Rooftop solar") && c.name().contains("kWh battery")) with = c;
        }
        if (with != null) {
            // The same panels without the battery.
            String panels = with.name().substring(0, with.name().indexOf(" + "));
            for (Candidate c : roof) if (c.name().equals(panels + ", no battery")) without = c;
        }
        if (with == null || without == null) return Optional.empty();
        double extraPrice = with.price().typical() - without.price().typical();
        double extraSaving = with.savingFirstYear() - without.savingFirstYear();
        if (extraPrice <= 0) return Optional.empty();
        String payback = extraSaving > 0 ? ", so on its own it pays back in about " + f.whole(extraPrice / extraSaving) + " years"
                : "";
        return Optional.of("A battery mainly buys backup in a cut: it costs about " + f.money(ReportFormat.rounded(extraPrice))
                + " more and adds about " + f.money(ReportFormat.rounded(Math.max(0, extraSaving))) + " a year" + payback + ".");
    }

    private Optional<String> heating() {
        List<String> names = new ArrayList<>();
        for (Left l : r.notRecommended()) {
            if (l.name().contains("heat pump") || l.name().contains("boiler")) names.add(l.name().toLowerCase());
        }
        if (names.isEmpty()) return Optional.empty();
        return Optional.of("The heating options do not pay off at your prices (" + String.join(", ", names)
                + "): see the reasons above and their pages.");
    }

    // ------------------------------------------------------------------ missing

    /** The "don't know" answers, in the report's words. */
    List<String> dontKnow() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("era", "when the building was built");
        fields.put("material", "the walls’ material");
        fields.put("wallInsulation", "wall insulation");
        fields.put("roofInsulation", "roof insulation");
        fields.put("floorInsulation", "basement or floor insulation");
        fields.put("windows", "the windows");
        fields.put("firewoodKind", "the kind of firewood");
        List<String> out = new ArrayList<>();
        fields.forEach((k, label) -> {
            if ("unknown".equals(a.path(k).asText(""))) out.add(label);
        });
        if (a.path("useAverage").asBoolean(false)) out.add("the bills (an average was used)");
        JsonNode spaces = a.get("spaces");
        if (spaces != null && spaces.isArray()) spaces.forEach(v -> {
            if ("notSure".equals(v.asText())) out.add("where there is free space");
        });
        return out;
    }

    /** Data that was not available for this report. */
    List<String> dataGaps() {
        List<String> out = new ArrayList<>();
        if (monthlyMeanC == null) out.add("the climate of the place (a year worked out without the seasons; no heating options)");
        if (found == null) {
            out.add("the maps (sun, wind, water, biomass, ground)");
        } else {
            if (found.solar() == null) out.add("the solar data");
            if (found.windUnavailable()) out.add("the wind map");
            if (found.hydroUnavailable()) out.add("the river map");
            if (found.bioUnavailable()) out.add("the biomass map");
            if (found.geoUnavailable()) out.add("the ground temperature map");
        }
        return out;
    }

    private void findings(StringBuilder b) {
        List<String> list = findings();
        if (list.isEmpty()) return;
        b.append("<h2>Key findings</h2><ul class=\"find\">");
        for (String s : list) b.append("<li>").append(esc(s)).append("</li>");
        b.append("</ul>");
    }

    private void missing(StringBuilder b) {
        List<String> unknown = dontKnow();
        List<String> gaps = dataGaps();
        if (unknown.isEmpty() && gaps.isEmpty()) return;
        b.append("<h2>What was missing</h2>");
        if (!unknown.isEmpty()) {
            b.append("<p class=\"small\">").append(esc("You answered “don’t know” for: " + String.join(", ", unknown)
                    + ". Typical values were used, so the figures that depend on them are less precise.")).append("</p>");
        }
        if (!gaps.isEmpty()) {
            b.append("<p class=\"small\">").append(esc("Not available for this report: " + String.join("; ", gaps)
                    + ". The parts that depend on it say so.")).append("</p>");
        }
    }

    private String range(Range v) {
        if (ReportFormat.rounded(v.low()) == ReportFormat.rounded(v.high())) return f.money(ReportFormat.rounded(v.low()));
        return f.moneyRange(ReportFormat.rounded(v.low()), ReportFormat.rounded(v.high()));
    }

    private String years(Range v) {
        return f.number(v.low(), 1) + "–" + (v.high() >= 20 ? "20+" : f.number(v.high(), 1));
    }
}
