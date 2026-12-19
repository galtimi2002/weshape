package com.weshape.backend.report;

import com.weshape.backend.calc.HeatPump;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.report.HeatPumpOption.Result;
import com.weshape.backend.report.HeatPumpOption.Variant;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/** The heat pump page (docs/decisions/2026-11-22-heat-pump.md). */
public final class HeatPumpPage {

    private final Result r;
    private final ReportFormat f;
    private final ReportFormat money;
    private final CountryTable table;

    public HeatPumpPage(Result result, ReportFormat format, ReportFormat usdFormat, CountryTable table) {
        this.r = result;
        this.f = format;
        this.money = result.currency() != null && !result.currency().equals(format.currencyCode()) ? usdFormat : format;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Heat pump</h1>");
        b.append("<p class=\"sub\">An electric heat pump takes heat from the outside air or the ground and gives the ")
                .append("home three to four times more heat than the electricity it uses. It heats the rooms and the water.</p>");
        if (r.status() != HeatPumpOption.Status.SHOWN) {
            return b.append("<div class=\"box\"><b>").append(esc(notShown())).append("</b></div>").toString();
        }
        b.append("<div class=\"box\"><span class=\"fl\">YOUR HEATING TODAY</span>")
                // With the basement or attic wanted heated: both ways the same warm home (KAN-215).
                .append(esc(WantedHeat.todayText(f, r.heatTodayKwh(), r.costToday(), fuels(), r.wanted(), r.heatKwh(),
                        r.fuelCost())))
                .append("</div>");
        List<Variant> v = r.variants();
        b.append("<table class=\"data cmp\"><thead><tr><th></th>");
        for (Variant x : v) b.append("<th class=\"head\">").append(esc(title(x))).append("</th>");
        b.append("</tr></thead><tbody>");
        row(b, Installers.PRICE, v, x -> money.moneyRange(x.price().low(), x.price().high())
                + (x.kind() == HeatPump.Kind.GROUND ? " + the boreholes (price coming soon)" : ""));
        // The heat it gives the home a year: what the home uses now (Gál Timea, 2026-12-05).
        row(b, "Heat delivered a year", v, x -> "about " + f.whole(r.heatKwh()) + NBSP + "kWh");
        row(b, "Heat per kWh of electricity", v, x -> f.number(x.factor().low(), 1) + "–" + f.number(x.factor().high(), 1)
                + " (about " + f.number(x.factor().typical(), 1) + ")");
        row(b, "Electricity it needs", v, x -> "about " + f.whole(x.electricityKwh().typical()) + NBSP + "kWh a year");
        row(b, r.wanted() == null ? "Running cost against today" : "Running cost against heating it all as today", v, x -> {
            double s = x.savingFirstYear().typical();
            return s >= 0 ? "about " + f.money(ReportFormat.rounded(s)) + " a year less"
                    : "about " + f.money(ReportFormat.rounded(-s)) + " a year more";
        });
        row(b, "Pays back in", v, x -> x.kind() == HeatPump.Kind.GROUND ? "– (needs the boreholes’ price)"
                : x.paybackYears() == null
                ? (x.savingFirstYear().typical() <= 0 ? "never: it costs more to run" : "more than " + Payback.YEARS + " years")
                : "about " + f.whole(x.paybackYears().typical()) + " years (" + f.whole(Math.floor(x.paybackYears().low()))
                + "–" + (x.paybackYears().high() >= Payback.YEARS ? Payback.YEARS + "+" : f.whole(Math.ceil(x.paybackYears().high())))
                + ")");
        row(b, "Money after 20 years", v, x -> money != f || x.kind() == HeatPump.Kind.GROUND ? "–"
                : (x.netCash20() < 0 ? "−" : "+") + f.money(ReportFormat.rounded(Math.abs(x.netCash20()))));
        row(b, "Bought again in year " + HeatPumpOption.REPLACE_YEAR, v, x -> "the machine, about "
                + money.money(ReportFormat.rounded(x.replaceCost())) + (x.kind() == HeatPump.Kind.GROUND ? "" : ", counted above")
                + (x.kind() == HeatPump.Kind.GROUND ? " (the boreholes last about 50 years)" : ""));
        row(b, "CO₂ avoided a year", v, x -> x.co2SavedKg() >= 0 ? "about " + f.mass(x.co2SavedKg())
                : "about " + f.mass(-x.co2SavedKg()) + " more");
        b.append("</tbody></table>");
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    private interface Cell {
        String text(Variant v);
    }

    private static void row(StringBuilder b, String label, List<Variant> vs, Cell cell) {
        b.append("<tr><td class=\"lbl\">").append(esc(label)).append("</td>");
        for (Variant v : vs) b.append("<td>").append(esc(cell.text(v))).append("</td>");
        b.append("</tr>");
    }

    static String title(Variant v) {
        return v.kind() == HeatPump.Kind.AIR ? "Air-to-water heat pump" : "Ground-source heat pump";
    }

    private String notShown() {
        return switch (r.status()) {
            case NO_HEATING -> "Not assessed: heating was not among what you want to power.";
            case NOT_OWNER -> "Not shown: it needs the owner’s agreement, and you said the home is rented or shared.";
            case NOTHING_TO_REPLACE -> "Not assessed: your bills do not show the heating apart (for example electric "
                    + "heating on the same bill as everything else).";
            case NO_CLIMATE -> "Not assessed: the climate of this place was not available.";
            case HOT_ZONE -> "Not needed: there is hardly any heating season here.";
            case SHOWN -> "";
        };
    }

    private String fuels() {
        List<String> names = new ArrayList<>();
        for (var e : r.replaced()) names.add(SituationPage.name(e).toLowerCase());
        return String.join(", ", names);
    }

    List<String> notes() {
        List<String> out = new ArrayList<>();
        out.add("Heat today: from your bills, the fuel × its heater’s efficiency (gas 83%, district heat 100%, a wood "
                + "stove 70%, a pellet boiler 78%), heating and hot water together, as an air-to-water heat pump with a "
                + "cylinder does both. All the fuel is counted as heating and hot water; if you also cook with gas, a little "
                + "of it stays.");
        Range air = HeatPump.AIR_FIELD;
        out.add("Heat per kWh of electricity: measured over whole seasons in existing German homes (Fraunhofer ISE field "
                + "trial: air " + f.number(air.low(), 1) + "–" + f.number(air.high(), 1) + ", ground "
                + f.number(HeatPump.GROUND_FIELD.low(), 1) + "–" + f.number(HeatPump.GROUND_FIELD.high(), 1)
                + "), adjusted for colder and milder climates with the EU lab tests. Older radiators that need hot "
                + "water make it lower, floor heating higher.");
        out.add("Running cost: the fuel you no longer buy, less the electricity at your own price ("
                + f.price(r.electricityPrice()).replace(NBSP, " ") + "/kWh). Both rise " + f.whole(Payback.PRICE_GROWTH * 100)
                + "% a year (an assumption).");
        String rate = "";
        if (money == f && !r.currency().equals("USD")) {
            String from = r.basis() == com.weshape.backend.prices.InstalledPrice.Basis.REGIONAL ? "EUR" : "USD";
            double perUsdFrom = table.perUsd(from).orElse(0.0);
            if (perUsdFrom > 0) {
                rate = " Converted at " + ("EUR".equals(from) ? "1 €" : "1 US$") + " = "
                        + f.price(table.perUsd(r.currency()).orElse(0.0) / perUsdFrom).replace(NBSP, " ")
                        + " (World Bank, " + table.year(r.currency()) + " average).";
            }
        } else if (money != f) {
            rate = " There is no exchange rate for your currency, so prices are in US dollars.";
        }
        out.add("Price: the equipment only, an air-to-water heat pump of about 8 kW in European shops (November 2026), "
                + "taxes included, before grants; outside Europe shop prices can differ. " + Installers.TYPICAL
                + " Installation is not included. "
                + "A ground-source heat pump also needs boreholes, which "
                + "are building work: their price is coming soon too, so its payback is not worked out yet. We do not give "
                + "an estimate of our own: what boreholes cost depends on the ground, how deep they must go, the local "
                + "drilling firms and wages, and can differ several times over, so a guess could mislead your decision. "
                + Installers.SOON + " Boreholes may "
                + "need a permit (for example in Hungary deeper than 20 m)." + rate);
        out.add("Lifetime: about " + HeatPumpOption.REPLACE_YEAR + " years for the machine (expert: 15–20), so it is "
                + "bought again in year " + HeatPumpOption.REPLACE_YEAR + " at today’s price.");
        out.add("Upkeep, not counted in the money: 1–2 hours a year (filters, keep the outdoor unit clear), and a yearly "
                + "check by a professional is advised.");
        return out;
    }
}
