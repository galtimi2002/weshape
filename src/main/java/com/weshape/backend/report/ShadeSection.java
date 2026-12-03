package com.weshape.backend.report;

import com.weshape.backend.calc.Shading;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The shade on the panels, for the rooftop and balcony pages (Gál Timea, 2026-11-30): what is lost over
 * the year, what causes most of it, and month by month the share of the direct sunlight shaded and
 * the hours a day the panels stand in shade, as bars (no SVG in the PDF).
 */
final class ShadeSection {

    private ShadeSection() {
    }

    /** The section, or "" when there is nothing to say (no drawing). */
    static String html(Shading.Result shade, ReportFormat f, String where) {
        if (shade == null) return "";
        StringBuilder b = new StringBuilder("<h2>Shade from what is around</h2>");
        if (shade.main() == null) {
            return b.append("<p class=\"small\">").append(esc("Nothing around " + where + " stands between it and the sun: "
                    + "no shade from the buildings and trees on the map or those you marked.")).append("</p>").toString();
        }
        b.append("<p class=\"small\">").append(esc("Over a year about " + percent(shade.yearLoss()) + " of what the panels "
                + "would make is lost to shade. Most of it comes from " + shade.main().name() + ", "
                + DrawnScene.whereFrom(shade.main()) + ", about " + f.length(shade.main().top()) + " high ("
                + percent(shade.mainShare()) + " of the shade)." + " The sun was followed hour by hour through the year; "
                + "shade takes only the direct sunlight, the light of the sky stays.")).append("</p>");
        double heightPx = 70;
        double max = 0;
        for (double v : shade.directShaded()) max = Math.max(max, v);
        b.append("<table class=\"chart\"><tr>");
        for (int m = 0; m < 12; m++) {
            int h = (int) Math.round(max > 0 ? shade.directShaded()[m] / max * heightPx : 0);
            b.append("<td class=\"month\" style=\"height:").append((int) heightPx + 2).append("px\">");
            if (h > 0) b.append("<div class=\"bar s1\" style=\"height:").append(h).append("px\"></div>");
            b.append("</td>");
        }
        b.append("</tr><tr>");
        for (int m = 0; m < 12; m++) {
            b.append("<td class=\"mname\">").append(SituationPage.MONTHS[m], 0, 3).append("<br/>")
                    .append(Math.round(shade.directShaded()[m] * 100)).append("%<br/>")
                    .append(hours(shade.hoursPerDay()[m])).append("</td>");
        }
        b.append("</tr></table><p class=\"small\">").append(esc("Each month: the share of the direct sunlight on the panels "
                + "that is shaded, and how many hours a day the middle of them stands in shade while the sun is on them."))
                .append("</p>");
        if (shade.warn()) { // the engineer, 2026-12-03: over 40% of the panels shaded
            b.append("<div class=\"box\"><b>").append(esc("Much of the panels is in shade")).append("</b><p class=\"small\">")
                    .append(esc("Over the year " + percent(shade.yearShaded()) + " of the direct sunlight on the panels is "
                            + "shaded. Where a few panels in a row are in shade, the whole row can make less, more than the "
                            + "loss above shows. Ask the installer about panel optimisers or microinverters, or about leaving "
                            + "the shaded part free.")).append("</p></div>");
        }
        return b.toString();
    }

    static String percent(double share) {
        double p = share * 100;
        if (p > 0 && p < 1) return "under 1%";
        return Math.round(p) + "%";
    }

    private static String hours(double h) {
        if (h <= 0) return "–";
        if (h < 1) return "&lt;1" + NBSP + "h";
        return Math.round(h) + NBSP + "h";
    }
}
