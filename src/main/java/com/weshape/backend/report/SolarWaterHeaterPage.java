package com.weshape.backend.report;

import com.weshape.backend.calc.Payback;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.report.SolarWaterHeater.Result;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/** The solar water heater page (docs/decisions/2026-11-22-solar-water-heater.md). */
public final class SolarWaterHeaterPage {

    private final Result r;
    private final ReportFormat f;
    private final ReportFormat money;
    private final CountryTable table;

    public SolarWaterHeaterPage(Result result, ReportFormat format, ReportFormat usdFormat, CountryTable table) {
        this.r = result;
        this.f = format;
        this.money = result.currency() != null && !result.currency().equals(format.currencyCode()) ? usdFormat : format;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Solar water heater</h1>");
        b.append("<p class=\"sub\">Collectors on the roof or in the garden heat water in a tank; what they do not cover, ")
                .append("your present heater still does.</p>");
        if (r.status() != SolarWaterHeater.Status.SHOWN) {
            return b.append("<div class=\"box\"><b>").append(esc(notShown())).append("</b></div>").toString();
        }
        b.append("<table class=\"data cmp\"><tbody>");
        row(b, "Size", f.number(r.areaM2().low(), 0) + "–" + f.number(r.areaM2().high(), 0) + NBSP + "m² of collector for "
                + r.people() + (r.people() == 1 ? " person" : " people") + ", with a tank of about "
                + f.whole(Math.round(r.people() * 80 / 50.0) * 50) + NBSP + "L");
        row(b, Installers.PRICE, money.moneyRange(r.price().low(), r.price().high()));
        row(b, "Hot water a year", "about " + f.whole(r.heatKwh()) + NBSP + "kWh of heat");
        row(b, "Covered by the sun", "about " + f.whole(r.cover() * 100) + "%");
        row(b, "It replaces", replaces() + ": about " + f.whole(r.fuelSavedKwh()) + NBSP + "kWh a year less");
        row(b, "Saved the first year", "about " + f.money(ReportFormat.rounded(r.savingFirstYear())));
        if (r.paybackYears() != null) {
            row(b, "Pays back in", "about " + f.whole(r.paybackYears().typical()) + " years ("
                    + f.whole(Math.floor(r.paybackYears().low())) + "–"
                    + (r.paybackYears().high() >= Payback.YEARS ? Payback.YEARS + "+" : f.whole(Math.ceil(r.paybackYears().high())))
                    + ")");
            row(b, "Money after 20 years", (r.netCash20() < 0 ? "−" : "+") + f.money(ReportFormat.rounded(Math.abs(r.netCash20()))));
        } else if (money == f) {
            row(b, "Pays back in", "more than " + Payback.YEARS + " years");
        }
        row(b, "Bought again", NewUsesPage.SOON + " (the pump and the controller)");
        row(b, "CO₂ avoided a year", "about " + f.mass(r.co2SavedKg()));
        b.append("</tbody></table>");
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    private static void row(StringBuilder b, String label, String value) {
        b.append("<tr><td class=\"lbl\">").append(esc(label)).append("</td><td>").append(esc(value)).append("</td></tr>");
    }

    private String notShown() {
        return switch (r.status()) {
            case NO_HOT_WATER -> "Not assessed: hot water was not among what you want to power.";
            case NO_PEOPLE -> "Not assessed: the number of people is needed.";
            case NO_PLACE -> "Not possible: it needs room on the roof or in the garden, and neither was offered.";
            case NOT_OWNER -> "Not shown: it needs the owner’s agreement, and you said the home is rented or shared.";
            case NOTHING_TO_REPLACE -> "Not assessed: we do not know what heats your water now.";
            case NO_SOLAR_DATA -> "Not assessed: the solar data for this place was not available.";
            case SHOWN -> "";
        };
    }

    private String replaces() {
        return switch (r.replaces()) {
            case GAS -> "Piped gas";
            case DISTRICT_HEAT -> "District heat";
            case GAS_BOTTLES -> "Bottled gas";
            case ELECTRICITY -> "Electricity";
            case FIREWOOD -> "Firewood";
            case PELLETS -> "Pellets";
            case GENERATOR -> "Generator fuel";
        };
    }

    List<String> notes() {
        List<String> out = new ArrayList<>();
        out.add("Hot water: " + f.whole(SolarWaterHeater.KWH_PER_PERSON) + NBSP + "kWh of heat a person a year, about 40 litres "
                + "a day at 60 °C (expert; the standard figure in German rules). More baths, more heat.");
        out.add("Covered by the sun: about " + f.whole(SolarWaterHeater.CENTRAL_EUROPE_COVER * 100) + "% in central Europe "
                + "(expert); here in proportion to the sun at your place (PVGIS), at most "
                + f.whole(SolarWaterHeater.MAX_COVER * 100) + "% (our estimate). In winter the sun covers less, in summer "
                + "nearly all.");
        out.add("It replaces: we take what heats the water now as " + replaces().toLowerCase()
                + " (the questions do not ask; we take piped gas first, then district heat, bottled gas, electricity, "
                + "firewood, pellets). The heater’s efficiency is " + f.whole(r.efficiency() * 100) + "%, and your own price, "
                + f.price(r.pricePerKwh()).replace(NBSP, " ") + "/kWh.");
        String rate = "";
        if (money == f && !"EUR".equals(r.currency())) {
            double perEur = table.perUsd("EUR").orElse(0.0);
            if (perEur > 0) {
                rate = " Converted at 1 € = " + f.price(table.perUsd(r.currency()).orElse(0.0) / perEur).replace(NBSP, " ")
                        + " (World Bank, " + table.year(r.currency()) + " average).";
            }
        } else if (money != f) {
            rate = " There is no exchange rate for your currency, so the price is in US dollars.";
        }
        out.add("Price: the equipment only, a 200 L set with collectors and tank in shops (November 2026), "
                + "€400–1,500 for 4 people; for " + r.people() + (r.people() == 1 ? " person" : " people")
                + " half of it is the same whatever the size (our estimate). Outside Europe shop prices can differ. "
                + Installers.TYPICAL + " Installation is not included. " + Installers.SOON + rate);
        out.add("Over the years: the price of energy rising " + f.whole(Payback.PRICE_GROWTH * 100)
                + "% a year (an assumption). A solar water heater lasts about 20 years (expert), so nothing is replaced.");
        out.add("Upkeep, not counted in the money: about an hour a year, a check every 1–2 years; hard water can leave "
                + "scale. If you also put solar panels on the roof, the two share its room.");
        return out;
    }
}
