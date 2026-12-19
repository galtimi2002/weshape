package com.weshape.backend.report;

import com.weshape.backend.calc.Boiler;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.Firewood;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.BoilerOption.Kind;
import com.weshape.backend.report.BoilerOption.Result;
import com.weshape.backend.report.BoilerOption.Variant;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/** The log and pellet boiler page (docs/decisions/2026-11-22-boilers.md). */
public final class BoilerPage {

    private final Result r;
    private final ReportFormat f;
    private final ReportFormat money;
    private final CountryTable table;

    public BoilerPage(Result result, ReportFormat format, ReportFormat usdFormat, CountryTable table) {
        this.r = result;
        this.f = format;
        this.money = result.currency() != null && !result.currency().equals(format.currencyCode()) ? usdFormat : format;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Wood and pellet boilers</h1>");
        b.append("<p class=\"sub\">A boiler that burns split logs or wood pellets and heats the radiators and the hot ")
                .append("water. It needs a dry place for the fuel and regular work: loading, cleaning, the ash.</p>");
        if (r.status() != BoilerOption.Status.SHOWN) {
            return b.append("<div class=\"box\"><b>").append(esc(notShown())).append("</b></div>").toString();
        }
        b.append("<div class=\"box\"><span class=\"fl\">YOUR HEATING TODAY</span>")
                // With the basement or attic wanted heated: both ways the same warm home (KAN-215).
                .append(esc(WantedHeat.todayText(f, r.heatTodayKwh(), r.costToday(), fuels(), r.wanted(), r.heatKwh(),
                        r.fuelCost())))
                .append("</div>");
        List<Variant> v = r.variants();
        b.append("<table class=\"data cmp\"><thead><tr><th></th>");
        for (Variant x : v) b.append("<th class=\"head\">").append(esc(title(x.kind()))).append("</th>");
        b.append("</tr></thead><tbody>");
        row(b, Installers.PRICE, v, x -> money.moneyRange(x.price().low(), x.price().high()));
        // The heat it gives the home a year: what the home uses now (Gál Timea, 2026-12-05).
        row(b, "Heat delivered a year", v, x -> "about " + f.whole(r.heatKwh()) + NBSP + "kWh");
        row(b, "Heat from the fuel", v, x -> pct(x.kind().boiler.efficiency.low()) + "–"
                + pct(x.kind().boiler.efficiency.high()) + " (about " + pct(x.kind().boiler.efficiency.typical()) + ")");
        row(b, "Fuel it needs a year", v, this::amount);
        row(b, "The fuel at your price", v, x -> x.fuelCostYear() == null ? "ask the local price (" + perUnit(x.kind()) + ")"
                : "about " + f.money(ReportFormat.rounded(x.fuelCostYear().typical())) + " a year");
        row(b, r.wanted() == null ? "Running cost against today" : "Running cost against heating it all as today", v, x -> {
            if (!x.hasMoney()) return "not known without your price";
            double s = x.savingFirstYear().typical();
            return s >= 0 ? "about " + f.money(ReportFormat.rounded(s)) + " a year less"
                    : "about " + f.money(ReportFormat.rounded(-s)) + " a year more";
        });
        row(b, "Pays back in", v, x -> {
            if (!x.hasMoney()) return "–";
            if (x.paybackYears() == null) {
                return x.savingFirstYear().typical() <= 0 ? "never: it costs more to run" : "more than " + Payback.YEARS + " years";
            }
            return "about " + f.whole(x.paybackYears().typical()) + " years (" + f.whole(Math.floor(x.paybackYears().low()))
                    + "–" + (x.paybackYears().high() >= Payback.YEARS ? Payback.YEARS + "+"
                    : f.whole(Math.ceil(x.paybackYears().high()))) + ")";
        });
        row(b, "Money after 20 years", v, x -> x.netCash20() == null || money != f ? "–"
                : (x.netCash20() < 0 ? "−" : "+") + f.money(ReportFormat.rounded(Math.abs(x.netCash20()))));
        // When parts are bought again: the engineer's figures to come (Gál Timea, 2026-12-05).
        row(b, "Bought again", v, x -> NewUsesPage.SOON);
        row(b, "CO₂ avoided a year", v, x -> x.co2SavedKg() >= 0 ? "about " + f.mass(x.co2SavedKg())
                : "about " + f.mass(-x.co2SavedKg()) + " more");
        row(b, "Your work", v, x -> x.kind() == Kind.LOG
                ? "loading about every 4 hours of burning, daily in winter; the wood (several hours a week)"
                : "cleaning weekly, the ash, ordering pellets; a yearly service");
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

    static String title(Kind k) {
        return k == Kind.LOG ? "Log boiler (wood gasification)" : "Pellet boiler";
    }

    private String pct(double share) {
        return f.whole(share * 100) + "%";
    }

    private String amount(Variant x) {
        if (x.kind() == Kind.PELLET) {
            return "about " + f.mass(x.amount().typical()) + " of pellets (" + f.mass(x.amount().low()) + "–"
                    + f.mass(x.amount().high()) + ")";
        }
        if (f.us()) {
            double cord = Firewood.Unit.CORD.stackedM3;
            return "about " + f.number(x.amount().typical() / cord, 1) + " cords of split logs ("
                    + f.number(x.amount().low() / cord, 1) + "–" + f.number(x.amount().high() / cord, 1) + ")";
        }
        return "about " + f.whole(x.amount().typical()) + NBSP + "stacked m³ of split logs (" + f.whole(x.amount().low())
                + "–" + f.whole(x.amount().high()) + ")";
    }

    private String perUnit(Kind k) {
        if (k == Kind.PELLET) return f.us() ? "per bag or ton" : "per bag or tonne";
        return f.us() ? "per cord" : "per stacked m³";
    }

    private String notShown() {
        return switch (r.status()) {
            case NO_HEATING -> "Not assessed: heating was not among what you want to power.";
            case NOT_OWNER -> "Not shown: it needs the owner’s agreement, and you said the home is rented or shared.";
            case NOT_A_HOUSE -> "Not shown: a wood or pellet boiler is for a house, not a flat.";
            case NO_GARDEN -> "Not shown: it suits a house in a village or on its edge, with a garden or land and room "
                    + "for the fuel; you did not give a garden or land. In towns the smoke matters for the air.";
            case NO_CLIMATE -> "Not assessed: the climate of this place was not available.";
            case HOT_ZONE -> "Not needed: there is hardly any heating season here.";
            case NOTHING_TO_REPLACE -> "Not assessed: your bills do not show the heating apart (for example electric "
                    + "heating on the same bill as everything else).";
            case LOW_DEMAND -> "Not recommended: your home uses about " + f.whole(r.heatKwh()) + NBSP + "kWh of heat a year, "
                    + "below about " + f.whole(Eligibility.MIN_BOILER_HEAT_KWH) + NBSP + "kWh, where a heat pump is simpler.";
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
                + "stove 70%, a pellet boiler 78%), heating and hot water together. The boiler replaces all of it.");
        out.add("Heat from the fuel: measured over whole seasons in homes (UK field trial of 67 biomass boilers: pellet "
                + "78%, log 81% on average; Austrian pellet boilers 65–85%). New boilers must reach at least "
                + pct(Boiler.ECODESIGN_BOILER_MIN) + " in the EU lab test. Wood: about 1,200–1,900 kWh per stacked m³ "
                + "depending on the kind and how dry it is; pellets about 5,000 kWh a tonne.");
        boolean anyPrice = r.variants().stream().anyMatch(Variant::hasMoney);
        out.add("Fuel price: only your own" + (anyPrice ? ", from what you pay now" : "") + ". We do not guess wood or "
                + "pellet prices; where you gave none, ask a local seller and compare it with what you pay today. "
                + "Prices rise " + f.whole(Payback.PRICE_GROWTH * 100) + "% a year (an assumption).");
        String rate = "";
        if (money == f && !r.currency().equals("USD")) {
            String from = r.basis() == InstalledPrice.Basis.REGIONAL ? "EUR" : "USD";
            double perUsdFrom = table.perUsd(from).orElse(0.0);
            if (perUsdFrom > 0) {
                rate = " Converted at " + ("EUR".equals(from) ? "1 €" : "1 US$") + " = "
                        + f.price(table.perUsd(r.currency()).orElse(0.0) / perUsdFrom).replace(NBSP, " ")
                        + " (World Bank, " + table.year(r.currency()) + " average).";
            }
        } else if (money != f) {
            rate = " There is no exchange rate for your currency, so prices are in US dollars.";
        }
        out.add("Price: the equipment only, in European shops (November 2026), taxes included: a 25 kW log boiler with "
                + "the 1,000 L buffer tank it needs (about 50 L per kW, at least 300 L), and a 15 kW pellet boiler with its "
                + "burner and hopper. Outside Europe shop prices can differ. " + Installers.TYPICAL + " Installation, a chimney liner or a fuel store "
                + "are not included. " + Installers.SOON + rate);
        out.add("Lifetime: about 20 years, so nothing is bought again within the 20 years counted.");
        out.add("Upkeep, not counted in the money: a log boiler is loaded by hand, a fill burns up to about 4 hours; a "
                + "pellet boiler needs weekly cleaning, the ash and a yearly service. Solid-fuel boilers have local air "
                + "rules; check them before you buy.");
        return out;
    }
}
