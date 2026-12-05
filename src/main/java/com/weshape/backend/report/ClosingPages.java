package com.weshape.backend.report;

import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The last two pages (docs/decisions/2026-11-22-last-pages.md), as page 9 of the sample report split in two:
 * "Assumptions and sources", then "Limitations and about WeShape Energy" with the logo and, at the very end, the
 * red notice "How old is this report?" (Gál Timea, 2026-11-22; wording to be checked by a lawyer,
 * docs/legal/questions-for-the-lawyer.md, question 4).
 */
public final class ClosingPages {

    /** When the equipment prices were researched (docs/research/equipment-prices.md). */
    public static final String PRICES_DATE = "November 2026";
    /** The expert's reference values and rules the report uses (docs/expert/). */
    public static final String EXPERT_VERSION = "version 2, 10 November 2026";

    /**
     * @param startedOn  the day the person started answering; null when the app did not send it
     * @param madeOn     the day the answers were sent and the report made
     * @param workedOut  the day this PDF was worked out (it can be made again later from the same answers)
     */
    public record Dates(LocalDate startedOn, LocalDate madeOn, LocalDate validUntil, LocalDate workedOut) {
    }

    private final ReportFormat f;
    private final String country;
    private final String currency;
    private final CountryTable table;
    private final Dates dates;

    public ClosingPages(ReportFormat format, String country, String currency, CountryTable table, Dates dates) {
        this.f = format;
        this.country = country;
        this.currency = currency;
        this.table = table;
        this.dates = dates;
    }

    // ------------------------------------------------------------------ page 1

    public String assumptions() {
        StringBuilder b = new StringBuilder("<h1>Assumptions and sources</h1>");
        b.append("<p class=\"sub\">").append(esc("The assumptions and data behind the figures in this report."))
                .append("</p>");
        b.append("<h2>Assumptions</h2>");
        // Parameter and value only, the basis left out (Gál Timea, 2026-12-05).
        rows(b, new String[]{"Parameter", "Value"}, assumptionRows().stream().map(r -> new String[]{r[0], r[1]}).toList());
        // The map layers only (Gál Timea, 2026-12-05); what else was used is named in one line, as its licences ask.
        b.append("<h2>Data and model sources</h2>");
        rows(b, new String[]{"Layer", "Source and version"}, sourceRows());
        b.append("<p class=\"small\">").append(esc("Also used: " + String.join("; ", otherSources()) + "."))
                .append("</p>");
        return b.toString();
    }

    List<String[]> assumptionRows() {
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"Analysis horizon", Payback.YEARS + " years", "The same for every option"});
        out.add(new String[]{"Discount rate", "None: money is not discounted",
                "Our choice: the money after " + Payback.YEARS + " years is the plain sum, easy to check"});
        out.add(new String[]{"Energy price growth", f.whole(Payback.PRICE_GROWTH * 100) + "% a year, from your own prices today",
                "An assumption"});
        out.add(new String[]{"Solar panel wear", f.number(Payback.PV_DEGRADATION * 100, 1) + "% less a year", "Expert"});
        out.add(new String[]{"Parts bought again", "Solar inverter and battery in year " + RooftopSolar.INVERTER_YEAR
                + ", heat pump in year " + HeatPumpOption.REPLACE_YEAR, "Expert lifetimes"});
        out.add(new String[]{"Electricity sent to the grid", "Worth nothing in the money",
                "Rules differ by country and change; the report says how much is left over"});
        out.add(new String[]{"Upkeep", "Described for each option, not counted in the money", "Decided by WeShape Energy"});
        out.add(new String[]{"Prices", "Equipment only, European shops, " + PRICES_DATE + ", taxes included",
                "Our research; converted to your currency"});
        out.add(new String[]{"Installation, grants, loans, permits", "Not included",
                "Installation: coming soon, from the companies on our website"});
        Co2.Electricity e = Co2.electricity(country);
        out.add(new String[]{"CO₂ factors", "Electricity " + f.whole(e.gPerKwh().typical()) + " g/kWh"
                + (e.known() ? " (your country)" : " (world average)") + "; fuels by kind",
                "Ember" + (e.known() ? " " + e.year() : "") + "; IPCC 2006 and AR6"});
        return out;
    }

    List<String[]> sourceRows() {
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"Solar resource", "PVGIS 5.3, European Commission Joint Research Centre"});
        out.add(new String[]{"Wind resource", "Global Wind Atlas 4.0, Technical University of Denmark (DTU) and World Bank Group"});
        out.add(new String[]{"Rivers", "RiverATLAS (HydroSHEDS)"});
        out.add(new String[]{"Protected areas", "In Europe: Natura 2000 and Nationally designated areas, European "
                + "Environment Agency; in the USA: PAD-US (USGS); in Canada: CPCAD (contains information licensed under the "
                + "Open Government Licence – Canada); in Australia: CAPAD (© Commonwealth of Australia, CC BY 4.0); "
                + "elsewhere, and where these could not be had: © OpenStreetMap contributors. The page on protected areas "
                + "names the exact versions."});
        out.add(new String[]{"Biomass around you", "MapSPAM 2020 (IFPRI); ESA CCI Biomass"});
        out.add(new String[]{"Ground temperature", "SoilTemp (Lembrechts et al. 2022); Global Heat Flow Database 2024 (IHFC)"});
        out.add(new String[]{"Climate", "ERA5 monthly temperatures, Copernicus Climate Change Service (ECMWF)"});
        return out;
    }

    /** The other data, named in one line under the sources: their licences ask for it (Ember, World Bank: CC BY 4.0). */
    List<String> otherSources() {
        int year = table.year(currency);
        return List.of(
                "electricity CO₂ " + Co2.electricityVersion(),
                "exchange rates and income groups World Bank" + (year > 0 ? ", " + year + " average" : "") + " (table built "
                        + table.built() + ")",
                "fuel CO₂ IPCC 2006 and AR6",
                "equipment prices from European shops, " + PRICES_DATE + " (WeShape Energy research)",
                "reference values and rules: WeShape Energy expert parameters, " + EXPERT_VERSION);
    }

    // ------------------------------------------------------------------ page 2

    public String about(String logo) {
        StringBuilder b = new StringBuilder("<h1>Limitations and about WeShape Energy</h1>");
        b.append("<h2>Limitations</h2><ul class=\"find\">");
        for (String l : limitations()) b.append("<li>").append(esc(l)).append("</li>");
        b.append("</ul>");
        b.append("<div class=\"box\"><b>Disclaimer.</b> ").append(esc("This report is general guidance based on the "
                + "answers you gave and on public data. It is not professional advice, a quote or an engineering design. "
                + "Have systems designed and installed by qualified professionals, and confirm local rules and permits "
                + "before you buy.")).append("</div>");
        b.append("<h2>About WeShape Energy</h2><table class=\"about\"><tr><td class=\"alogo\"><img src=\"").append(logo)
                .append("\" alt=\"WeShape Energy\"/></td><td>").append(esc("WeShape Energy helps households see which "
                + "renewable energy suits their home: the sun, wind, water, biomass and ground at the address, what each "
                + "option would cost and save, and how sure the figures are. We care about the future of green energy."))
                .append("</td></tr></table>");
        b.append("<div class=\"notice\"><div class=\"ntitle\">").append(esc("How old is this report?")).append("</div>");
        for (String n : notice()) b.append("<p>").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    List<String> limitations() {
        return List.of(
                "Figures are estimates from satellite data, public databases, an energy expert’s reference values and "
                        + "a few estimates of our own, marked “our estimate”. They are not quotes or engineering designs.",
                "Prices are for the equipment only. Installation, grants, loans and permits are not included; real quotes "
                        + "may change the ranking, most where the work is a large part of the cost. " + Installers.SOON,
                "The results depend on your answers: a bill, a size or a fuel given wrongly changes the figures.",
                "Permits, safety distances and grid rules are given as typical requirements: confirm them locally.",
                "Uncertain inputs are shown as ranges and marked; options without reliable data are said to be not "
                        + "known, not unsuitable.");
    }

    /** The red notice, on the very last page only. */
    List<String> notice() {
        String answered = dates.startedOn() == null || dates.startedOn().equals(dates.madeOn())
                ? "on " + f.date(dates.madeOn())
                : "from " + f.date(dates.startedOn()) + " to " + f.date(dates.madeOn());
        int year = table.year(currency);
        return List.of(
                "Your answers were given " + answered + ". This report was worked out on " + f.date(dates.workedOut())
                        + ", with these data: equipment prices " + PRICES_DATE + "; exchange rates World Bank"
                        + (year > 0 ? " " + year : "") + "; electricity CO₂ " + Co2.electricityVersion()
                        + "; solar PVGIS 5.3; wind Global Wind Atlas 4.0; climate ERA5; expert parameters "
                        + EXPERT_VERSION + ".",
                "It is valid until " + f.date(dates.validUntil()) + ". After that date prices, data and rules may have "
                        + "changed, and the app may not have been updated. WeShape Energy takes no responsibility for "
                        + "decisions made on this report after that date: make a new assessment in the app.");
    }

    private static void rows(StringBuilder b, String[] head, List<String[]> rows) {
        b.append("<table class=\"data\"><thead><tr>");
        for (String h : head) b.append("<th>").append(esc(h)).append("</th>");
        b.append("</tr></thead><tbody>");
        for (String[] r : rows) {
            b.append("<tr>");
            for (String c : r) b.append("<td>").append(esc(c)).append("</td>");
            b.append("</tr>");
        }
        b.append("</tbody></table>");
    }
}
