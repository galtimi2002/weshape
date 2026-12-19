package com.weshape.backend.report;

import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.SolarPv;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.report.RooftopSolar.Result;
import com.weshape.backend.report.RooftopSolar.Variant;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The rooftop solar page: the roof, the two sizes side by side, the monthly production and how it was
 * worked out. Decided with Gál Timea on 2026-11-22 (docs/decisions/2026-11-22-rooftop-solar.md): one page,
 * "Small system: what you use in the day" and "Larger system: a year's electricity".
 */
public final class RooftopSolarPage {

    /** A panel of today, W, for "about 3 panels" [Judgement, WeShape]. */
    static final double PANEL_W = 450;

    private final Result r;
    private final ReportFormat f;
    /** Money in US dollars when there is no rate for the person's currency. */
    private final ReportFormat money;
    private final double[] monthlyPerKwp;
    private final CountryTable table;
    /** The price saved is the average of mains and generator electricity (KAN-216, Gál Timea, 2026-12-19). */
    private final boolean withGenerator;

    /**
     * @param monthlyPerKwp PVGIS kWh per kWp at the best tilt for each month, January first; null for none
     */
    public RooftopSolarPage(Result result, ReportFormat format, ReportFormat usdFormat, double[] monthlyPerKwp,
                            CountryTable table) {
        this(result, format, usdFormat, monthlyPerKwp, table, false);
    }

    /** @param withGenerator the home's electricity includes a generator's, so the price is the two averaged */
    public RooftopSolarPage(Result result, ReportFormat format, ReportFormat usdFormat, double[] monthlyPerKwp,
                            CountryTable table, boolean withGenerator) {
        this.withGenerator = withGenerator;
        this.r = result;
        this.f = format;
        this.money = result.perWatt() != null && result.perWatt().inUsd() ? usdFormat : format;
        this.monthlyPerKwp = monthlyPerKwp;
        this.table = table;
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Rooftop solar</h1>");
        b.append("<p class=\"sub\">Solar panels on the parts of your roof that get the sun. The money counts only the ")
                .append("electricity your home uses at the moment it is made. What is left over goes to the grid and is ")
                .append("counted as worth nothing, because the rules for selling it differ by country and change.</p>");
        if (r.status() != RooftopSolar.Status.SHOWN) {
            b.append("<div class=\"box\"><b>").append(esc(notShown())).append("</b></div>");
            if (!r.roofNotes().isEmpty()) b.append(roof());
            return b.toString();
        }
        b.append(roof());
        b.append("<h2>Your options on the roof</h2>").append(table());
        b.append(ShadeSection.html(r.shade(), f, "the roof"));
        if (monthlyPerKwp != null && monthlyPerKwp.length == 12) {
            b.append("<h2>Electricity made each month (kWh)</h2>").append(chart());
        }
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(n).append("</p>");
        return b.append("</div>").toString();
    }

    private String notShown() {
        return switch (r.status()) {
            case NO_ROOF -> "Not assessed: the roof was not among the places with free space.";
            case NOT_OWNER -> "Not shown: panels on the roof need the owner’s agreement, and you said the home is rented or shared.";
            case NO_ELECTRICITY -> "Not assessed: no electricity bill to compare with.";
            case NO_SOLAR_DATA -> "Not assessed: the solar data for this place was not available.";
            case ROOF_KEPT_FREE -> "Not possible: the part of the roof facing the sun is kept free.";
            case ROOF_TOO_SMALL -> "Not possible: less than " + f.number(RooftopSolar.MIN_KWP, 1) + NBSP
                    + "kWp fits on the part of the roof facing the sun.";
            case SHOWN -> "";
        };
    }

    private String roof() {
        StringBuilder b = new StringBuilder("<div class=\"box\"><span class=\"fl\">YOUR ROOF</span>");
        List<String> lines = new ArrayList<>(r.roofNotes());
        if (r.roofKwp() != null) {
            lines.add("Room for about " + f.number(r.roofKwp().low(), 1) + "–" + f.number(r.roofKwp().high(), 1) + NBSP
                    + "kWp of panels (kWp: the panels’ power in full sun; about "
                    + Math.max(1, Math.round(r.roofKwp().low() * 1000 / PANEL_W)) + "–"
                    + Math.max(1, Math.round(r.roofKwp().high() * 1000 / PANEL_W)) + " panels). "
                    + "Not all of the roof can be used: " + f.whole(SolarPv.USABLE_ROOF_SHARE.low() * 100) + "–" + f.whole(SolarPv.USABLE_ROOF_SHARE.high() * 100)
                    + "% of it, because of the edges and the gaps between panels; " + f.number(SolarPv.ROOF_M2_PER_KWP.low(), 1) + "–"
                    + f.number(SolarPv.ROOF_M2_PER_KWP.high(), 1) + NBSP + "m² for each kWp");
        }
        if (r.yieldPerKwp() != null) {
            lines.add("Each kWp makes " + range(r.yieldPerKwp(), 10) + NBSP + "kWh a year on this roof");
        }
        for (int i = 0; i < lines.size(); i++) b.append(i == 0 ? "" : "<br/>").append(esc(lines.get(i)));
        return b.append("</div>").toString();
    }

    // ------------------------------------------------------------------ the two sizes

    private String table() {
        List<Variant> v = r.variants();
        StringBuilder b = new StringBuilder("<table class=\"data cmp\"><thead><tr><th></th>");
        for (Variant x : v) {
            b.append("<th class=\"head\">").append(esc(title(x))).append("<br/><span class=\"why\">")
                    .append(esc(subtitle(x))).append("</span></th>");
        }
        b.append("</tr></thead><tbody>");
        row(b, "Size", v, x -> f.number(x.kWp(), 1) + NBSP + "kWp, about " + panels(x) + " panels"
                + (x.roofLimited() ? " (as much as the roof takes)" : ""));
        row(b, "Battery", v, x -> x.battery() == null ? "none" : f.number(x.battery().kwh(), 1) + NBSP + "kWh"
                + (x.battery().forCuts() ? " (sized for your power cuts)" : ""));
        // As in the sample report: total price = price per kWp × installed capacity.
        row(b, Installers.PRICE + " for this size", v, x -> money.moneyRange(x.price().low(), x.price().high())
                + (x.battery() != null ? " (panels and battery)"
                : " (" + money.moneyRange(x.price().low() / x.kWp(), x.price().high() / x.kWp()) + "/kWp × "
                + f.number(x.kWp(), 1) + NBSP + "kWp)"));
        row(b, "Made a year", v, x -> f.whole(x.productionKwh().typical()) + NBSP + "kWh");
        row(b, "Used at home", v, x -> "about " + f.whole(x.usedKwh().typical()) + NBSP + "kWh ("
                + f.whole(100 * x.usedKwh().typical() / x.productionKwh().typical()) + "%)");
        row(b, "Left over for you", v, x -> "about " + f.whole(x.leftOverKwh().typical()) + NBSP + "kWh a year");
        row(b, "Saved the first year", v, x -> "about " + f.money(ReportFormat.rounded(x.savingFirstYear().typical()))
                + " (" + f.moneyRange(x.savingFirstYear().low(), x.savingFirstYear().high()) + ")");
        row(b, "Pays back in", v, x -> x.paybackYears() == null ? "more than " + Payback.YEARS + " years"
                : "about " + f.whole(x.paybackYears().typical()) + " years (" + f.whole(Math.floor(x.paybackYears().low()))
                + "–" + (x.paybackYears().high() >= Payback.YEARS ? Payback.YEARS + "+" : f.whole(Math.ceil(x.paybackYears().high())))
                + ")");
        row(b, "Money after 20 years", v, x -> sameCurrency() ? signed(x.netCash20()) : "–");
        row(b, "Bought again in year " + RooftopSolar.INVERTER_YEAR, v, x -> x.battery() == null
                ? "the inverter, about " + money.money(ReportFormat.rounded(x.inverterCost())) + ", counted above"
                : "the inverter and the battery, about " + money.money(ReportFormat.rounded(x.inverterCost() + x.battery().cost()))
                + ", counted above");
        row(b, "In a power cut", v, x -> x.battery() == null ? "off: panels alone stop when the grid is down"
                : "keeps the fridge, lights and router on for about " + f.whole(x.battery().backupHours().low()) + "–"
                + f.whole(x.battery().backupHours().high()) + " hours");
        row(b, "CO₂ avoided a year", v, x -> "about " + f.mass(x.co2SavedKg()));
        return b.append("</tbody></table>").toString();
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
        return switch (v.size()) {
            case DAYTIME -> "Small system: what you use in the day";
            case YEARLY -> "Larger system: a year’s electricity";
            case YEARLY_WITH_BATTERY -> "Larger system with a battery";
        };
    }

    private String subtitle(Variant v) {
        return switch (v.size()) {
            case DAYTIME -> "Makes about a third of your year’s electricity, so most of it is used as it is made";
            case YEARLY -> "Makes about as much as you use in a year, but much of it at midday in summer, when the home needs little";
            case YEARLY_WITH_BATTERY -> "The same panels; the battery keeps part of the midday left-over for the evening, "
                    + "and the home on in a power cut";
        };
    }

    private static long panels(Variant v) {
        return Math.max(1, Math.round(v.kWp() * 1000 / PANEL_W));
    }

    private boolean sameCurrency() {
        return money == f;
    }

    private String signed(double v) {
        String s = f.money(ReportFormat.rounded(Math.abs(v)));
        return v < 0 ? "−" + s : "+" + s;
    }

    private String range(Range r, double step) {
        String lo = f.whole(Math.round(r.low() / step) * step);
        String hi = f.whole(Math.round(r.high() / step) * step);
        return lo.equals(hi) ? "about " + lo : lo + "–" + hi;
    }

    // ------------------------------------------------------------------ the monthly chart

    /** Bars for each month, one per size, drawn as a table (no SVG in the PDF). */
    private String chart() {
        // Each month as PVGIS has it, less that month's shade (more in winter), scaled to the year's yield.
        double[] perKwp = monthlyPerKwp.clone();
        if (r.shade() != null) {
            for (int m = 0; m < 12; m++) perKwp[m] *= 1 - r.shade().monthLoss()[m];
        }
        double yieldFactor = r.yieldPerKwp().typical() / sum(perKwp);
        // The battery does not change what the panels make.
        List<Variant> panels = r.variants().stream().filter(x -> x.battery() == null).toList();
        List<Variant> v = panels.isEmpty() ? r.variants() : panels;
        double max = 0;
        double[][] kwh = new double[v.size()][12];
        for (int i = 0; i < v.size(); i++) {
            for (int m = 0; m < 12; m++) {
                kwh[i][m] = perKwp[m] * yieldFactor * v.get(i).kWp();
                max = Math.max(max, kwh[i][m]);
            }
        }
        double heightPx = 110;
        StringBuilder b = new StringBuilder("<table class=\"chart\"><tr>");
        for (int m = 0; m < 12; m++) {
            b.append("<td class=\"month\">");
            for (int i = 0; i < v.size(); i++) {
                int h = (int) Math.max(1, Math.round(kwh[i][m] / max * heightPx));
                b.append("<div class=\"bar s").append(i).append("\" style=\"height:").append(h).append("px\"></div>");
            }
            b.append("</td>");
        }
        b.append("</tr><tr>");
        for (int m = 0; m < 12; m++) {
            b.append("<td class=\"mname\">").append(SituationPage.MONTHS[m], 0, 3).append("<br/>");
            for (int i = 0; i < v.size(); i++) {
                if (i > 0) b.append(" · ");
                b.append(f.whole(kwh[i][m]));
            }
            b.append("</td>");
        }
        b.append("</tr></table><p class=\"small\">");
        for (int i = 0; i < v.size(); i++) {
            b.append("<span class=\"key s").append(i).append("\">&#160;&#160;&#160;</span> ")
                    .append(esc(i == 0 ? "Small system" : "Larger system")).append("&#160;&#160;&#160;");
        }
        b.append(esc("Each month’s share of the year from PVGIS. The summer months make several times more than the "
                + "winter ones: that is when most is left over."));
        return b.append("</p>").toString();
    }

    private static double sum(double[] v) {
        double s = 0;
        for (double x : v) s += x;
        return s;
    }

    // ------------------------------------------------------------------ how it was worked out

    List<String> notes() {
        List<String> out = new ArrayList<>();
        InstalledPrice.PerWatt p = r.perWatt();
        out.add(esc("Price: the equipment only (panels, inverter, mounting and cables), taxes included, before any grant, "
                + "from European shops in November 2026: " + money.moneyRange(p.perWatt().low() * 1000, p.perWatt().high() * 1000)
                + " per kWp for a typical " + f.whole(InstalledPrice.TYPICAL_KWP) + NBSP + "kWp home system, that is "
                + money.price(p.perWatt().low()).replace(NBSP, " ") + "–" + money.price(p.perWatt().high()).replace(NBSP, " ")
                + " per watt of panels, "
                + "multiplied by the size of your system. " + Installers.TYPICAL + " Outside Europe "
                + "shop prices can differ (import duties and taxes). A smaller system costs more for each kWp, because about "
                + f.whole(InstalledPrice.FIXED_SHARE * 100) + "% of the price (the inverter, cables) is the same whatever "
                + "the size (our estimate). Installation is not included. " + Installers.SOON + " "
                + rate()));
        out.add(esc("Used at home: measured in 144 homes (European Commission JRC, 2014): a system making a third of the "
                + "year’s electricity is "
                + f.whole(SelfConsumption.THIRD.low() * 100) + "–" + f.whole(SelfConsumption.THIRD.high() * 100)
                + "% used as it is made, one making the whole year’s 20–40%. The rest is left over: you can store it in a battery, or use it for hot water or an electric car "
                + "at midday. It is not counted in the money."));
        out.add(esc("Saving: the electricity used at home × "
                + (withGenerator ? "the average price of your mains and generator electricity ("
                        + f.price(firstPrice()) + "/kWh, by how many kWh each gives)"
                        : "your own price (" + f.price(firstPrice()) + "/kWh, from your bills)") + ". Over the years we count your price rising "
                + f.whole(Payback.PRICE_GROWTH * 100) + "% a year: an assumption, since no one knows future prices, and they may rise faster or slower. "
                + "We also count the panels making " + f.number(Payback.PV_DEGRADATION * 100, 1) + "% less each year as they age."));
        out.add(esc("Lifetime: the panels last about 25 years; the inverter, which turns their power into household "
                + "electricity, about " + RooftopSolar.INVERTER_YEAR + " years, so it is bought once more in year "
                + RooftopSolar.INVERTER_YEAR + " (we count " + f.whole(RooftopSolar.INVERTER_SHARE * 100) + "% of the "
                + "system’s price). The payback and the money after 20 years include it."));
        r.variants().stream().filter(x -> x.battery() != null).findFirst().ifPresent(x -> out.add(esc(batteryNote(x))));
        out.add(esc("Payback: the year the savings have paid the price. The range comes from the price and the saving "
                + "both being uncertain, combined as they usually combine, not worst with worst."));
        out.add(esc("Upkeep, not counted in the money: look at the panels once or twice a year and rinse them if dusty "
                + "(1–2 hours), and have a technician check the system every 5 years."));
        return out;
    }

    private String batteryNote(Variant x) {
        RooftopSolar.Battery bat = x.battery();
        String size = "Battery: " + f.whole(RooftopSolar.BATTERY_KWH_PER_KWP) + NBSP + "kWh for each kWp of panels to keep "
                + "the midday left-over for the evening (beyond about 0.5–1 kWh per kWp it adds little: Luthander and others, "
                + "2015)";
        if (bat.forCuts()) {
            size += "; larger here because of your power cuts, as the expert advises for cuts like yours";
        }
        return size + ". With a battery, " + f.whole(com.weshape.backend.calc.SelfConsumption.BATTERY_GAIN.low() * 100) + "–"
                + f.whole(com.weshape.backend.calc.SelfConsumption.BATTERY_GAIN.high() * 100) + " more of every 100 kWh made is "
                + "used at home (HTW Berlin; Luthander 2015). Price: home batteries in European shops, "
                + money.moneyRange(batteryPerKwhLow(x), batteryPerKwhHigh(x))
                + " per kWh, and " + f.whole(RooftopSolar.HYBRID_EXTRA * 100) + "% more for the inverter that keeps the home "
                + "on in a cut (our estimate). A home battery lasts about " + RooftopSolar.BATTERY_YEAR + " years (expert), "
                + "so it is bought again in year " + RooftopSolar.BATTERY_YEAR + " at today’s price. In a cut it keeps the "
                + "essentials (5–10 kWh a day) on; more if you switch off what you do not need.";
    }

    private static double batteryPerKwhLow(Variant x) {
        return x.battery().price().low() / x.battery().kwh();
    }

    private static double batteryPerKwhHigh(Variant x) {
        return x.battery().price().high() / x.battery().kwh();
    }

    private double firstPrice() {
        Variant v = r.variants().get(0);
        return v.savingFirstYear().typical() / v.usedKwh().typical();
    }

    private String rate() {
        InstalledPrice.PerWatt p = r.perWatt();
        if (p.inUsd()) {
            return "There is no exchange rate for your currency, so prices are in US dollars.";
        }
        String bandCurrency = p.basis() == InstalledPrice.Basis.REGIONAL ? regionCurrency(p.region()) : "USD";
        if (bandCurrency.equals(p.currency())) return "";
        double perUsdTo = table.perUsd(p.currency()).orElse(0.0);
        double perUsdFrom = table.perUsd(bandCurrency).orElse(0.0);
        if (!(perUsdFrom > 0)) return "";
        String one = "EUR".equals(bandCurrency) ? "1 €" : "USD".equals(bandCurrency) ? "1 US$" : "1 " + bandCurrency;
        return "Converted at " + one + " = " + f.price(perUsdTo / perUsdFrom).replace(NBSP, " ") + " (World Bank, "
                + table.year(p.currency()) + " average).";
    }

    private static String regionCurrency(String region) {
        return switch (region) {
            case "Central and Eastern Europe", "Western Europe", InstalledPrice.EUROPEAN_SHOPS -> "EUR";
            case "Brazil" -> "BRL";
            case "India" -> "INR";
            case "South Africa" -> "ZAR";
            default -> "USD";
        };
    }
}
