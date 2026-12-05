package com.weshape.backend.report;

import com.weshape.backend.calc.Payback;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.report.BalconySolar.Result;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/** The balcony solar page (docs/decisions/2026-11-22-balcony-solar.md). */
public final class BalconySolarPage {

    private final Result r;
    private final ReportFormat f;
    private final ReportFormat money;
    private final String countryName;
    private final CountryTable table;

    public BalconySolarPage(Result result, ReportFormat format, ReportFormat usdFormat, String countryName,
                            CountryTable table) {
        this.r = result;
        this.f = format;
        this.money = result.currency() != null && !result.currency().equals(format.currencyCode()) ? usdFormat : format;
        this.countryName = countryName;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Balcony solar</h1>");
        b.append("<p class=\"sub\">A small set you hang on the balcony railing or a wall and plug into a socket: ")
                .append("no roof work and no installer, so it also suits tenants.</p>");
        if (r.status() != BalconySolar.Status.SHOWN) {
            return b.append("<div class=\"box\"><b>").append(esc(notShown())).append("</b></div>").toString();
        }
        b.append("<div class=\"box\"><span class=\"fl\">THE RULES</span>").append(esc(rules())).append("</div>");
        b.append("<table class=\"data cmp\"><tbody>");
        row(b, "Size", (r.panels() == 1 ? "1 panel" : r.panels() + " panels") + ", about " + f.whole(r.watts()) + NBSP
                + "W" + (r.panels() == 2 ? ", with an inverter of at most " + f.whole(BalconySolar.limitW(f.country())) + NBSP
                + "W" : ""));
        row(b, "Facing", facing());
        row(b, "Price of the set", money.moneyRange(r.price().low(), r.price().high()) + ", you plug it in yourself");
        row(b, "Made a year", f.whole(r.productionKwh().typical()) + NBSP + "kWh");
        row(b, "Used at home", "about " + f.whole(r.usedKwh().typical()) + NBSP + "kWh ("
                + f.whole(100 * r.usedKwh().typical() / r.productionKwh().typical()) + "%)");
        row(b, "Left over for you", "about " + f.whole(r.leftOverKwh().typical()) + NBSP + "kWh a year");
        row(b, "Saved the first year", "about " + f.money(ReportFormat.rounded(r.savingFirstYear().typical())));
        if (r.paybackYears() != null) {
            row(b, "Pays back in", "about " + f.whole(r.paybackYears().typical()) + " years ("
                    + f.whole(Math.floor(r.paybackYears().low())) + "–"
                    + (r.paybackYears().high() >= Payback.YEARS ? Payback.YEARS + "+" : f.whole(Math.ceil(r.paybackYears().high())))
                    + ")");
            row(b, "Money after 20 years", (r.netCash20() < 0 ? "−" : "+") + f.money(ReportFormat.rounded(Math.abs(r.netCash20()))));
        } else if (r.simplePayback() == null && money == f) {
            row(b, "Pays back in", "more than " + Payback.YEARS + " years");
        }
        row(b, "Bought again", NewUsesPage.SOON + " (the small inverter)");
        row(b, "CO₂ avoided a year", "about " + f.mass(r.co2SavedKg()));
        b.append("</tbody></table>");
        if (r.monthly() != null) b.append(chart());
        b.append(ShadeSection.html(r.shade(), f, "the balcony"));
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    private static void row(StringBuilder b, String label, String value) {
        b.append("<tr><td class=\"lbl\">").append(esc(label)).append("</td><td>").append(esc(value)).append("</td></tr>");
    }

    private String notShown() {
        return switch (r.status()) {
            case NO_BALCONY -> "Not assessed: a balcony or wall was not among the places with free space.";
            case NOT_DRAWN -> "Not assessed: the balcony was not drawn on the building, so where it is, which way it "
                    + "faces and how long it is are not known.";
            case NO_ELECTRICITY -> "Not assessed: no electricity bill to compare with.";
            case NO_SOLAR_DATA -> "Not assessed: the solar data for an upright panel could not be read just now. "
                    + "Make the report again later.";
            case SHOWN -> "";
        };
    }

    private String facing() {
        String way = switch (r.facing()) {
            case "south" -> "South";
            case "north" -> "North";
            case "east" -> "East";
            case "west" -> "West";
            case "southEast" -> "South-east";
            case "southWest" -> "South-west";
            case "northEast" -> "North-east";
            case "northWest" -> "North-west";
            default -> "East or west";
        };
        String s = way + ", the panels upright: about " + f.whole(Math.round(r.yieldPerKwp() / 10) * 10) + NBSP
                + "kWh a year for each kWp";
        return r.facingAsked() ? s : s + " (the direction was not asked; the middle case)";
    }

    /** "southWest" as "south-west". */
    private static String words(String way) {
        return way.replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(java.util.Locale.ROOT);
    }

    private String rules() {
        String where = countryName == null || countryName.isBlank() ? "your country" : countryName;
        String rule = switch (r.rule()) {
            case ALLOWED -> "Allowed in " + where + " up to " + f.whole(BalconySolar.limitW(f.country())) + NBSP
                    + "W, with a simple registration or none.";
            case REPORTED_NOT_ALLOWED -> "Reported as not generally allowed in " + where
                    + ": ask your grid operator before buying.";
            case STATE_BY_STATE -> "In the United States it depends on the state: about ten states have plug-in laws "
                    + "(Utah first, up to 1,200 W). Check your state’s rule and your utility.";
            case NEEDS_APPROVAL -> "No plug-in rule was found for " + where + ": any panel connected to the grid needs "
                    + "the distributor’s approval.";
            case NEEDS_REGISTRATION -> "In South Africa every grid-tied system must be registered, even one that sells "
                    + "nothing to the grid.";
            case UNKNOWN -> "We do not know the plug-in rule for " + where + ": ask your grid operator before buying.";
        };
        if (r.tenant()) rule += " As a tenant, you may need the owner’s agreement to fix it to the railing or wall.";
        return rule;
    }

    private String chart() {
        double max = 0;
        for (double v : r.monthly()) max = Math.max(max, v);
        StringBuilder b = new StringBuilder("<h2>Electricity made each month (kWh)</h2><table class=\"chart\"><tr>");
        for (int m = 0; m < 12; m++) {
            int h = (int) Math.max(1, Math.round(r.monthly()[m] / max * 90));
            b.append("<td class=\"month\" style=\"height:92px\"><div class=\"bar s0\" style=\"height:").append(h)
                    .append("px;width:55%\"></div></td>");
        }
        b.append("</tr><tr>");
        for (int m = 0; m < 12; m++) {
            b.append("<td class=\"mname\">").append(SituationPage.MONTHS[m], 0, 3).append("<br/>")
                    .append(f.whole(r.monthly()[m])).append("</td>");
        }
        return b.append("</tr></table>").toString();
    }

    List<String> notes() {
        List<String> out = new ArrayList<>();
        out.add("Yield: PVGIS (European Commission JRC) for a panel hanging upright, facing "
                + ("eastWest".equals(r.facing()) ? "east and west (the mean of the two)" : words(r.facing()))
                + ". Upright panels make less in a year than tilted ones on a roof"
                + ("south".equals(r.facing()) ? ", but more evenly over the year: the low winter sun shines straight at them." : "."));
        String rate = "";
        if (money == f && !"EUR".equals(r.currency())) {
            double to = table.perUsd(r.currency()).orElse(0.0);
            double eur = table.perUsd("EUR").orElse(0.0);
            if (eur > 0) rate = " Converted at 1 € = " + f.price(to / eur).replace(NBSP, " ") + " (World Bank, "
                    + table.year(r.currency()) + " average).";
        } else if (money != f) {
            rate = " There is no exchange rate for your currency, so the price is in US dollars.";
        }
        out.add("Price: complete sets in European shops, November 2026 (our research): one panel about €"
                + f.whole(BalconySolar.ONE_PANEL_EUR.low()) + "–" + f.whole(BalconySolar.ONE_PANEL_EUR.high())
                + ", two panels about €" + f.whole(BalconySolar.TWO_PANELS_EUR.low()) + "–"
                + f.whole(BalconySolar.TWO_PANELS_EUR.high()) + ", tax included. Elsewhere shop prices may differ. " + Installers.TYPICAL + rate);
        out.add("Used at home: such a small set makes far less than the home uses, so most of it is used as it is made "
                + "(European Commission JRC, 2014: 60–90% for a system making a third of the year’s electricity). "
                + "Nothing is sold to the grid.");
        out.add("Over the years: your electricity price rising " + f.whole(Payback.PRICE_GROWTH * 100)
                + "% a year (an assumption), the panels making " + f.number(Payback.PV_DEGRADATION * 100, 1)
                + "% less each year. The small inverter on the panel lasts 20–25 years, so nothing is replaced within 20 years.");
        out.add("Upkeep, not counted in the money: wipe the panels now and then and check the cable and plug.");
        return out;
    }
}
