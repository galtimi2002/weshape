package com.weshape.backend.report;

import com.weshape.backend.calc.Biogas;
import com.weshape.backend.calc.Eligibility;
import com.weshape.backend.calc.Hydro;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.report.OtherOptions.BiogasResult;
import com.weshape.backend.report.OtherOptions.CookingResult;
import com.weshape.backend.report.OtherOptions.HydroResult;
import com.weshape.backend.report.OtherOptions.Result;
import com.weshape.backend.report.OtherOptions.WindResult;

import java.util.ArrayList;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.NBSP;
import static com.weshape.backend.report.ReportFormat.esc;

/** Small wind, micro-hydro, biogas and clean cooking on one page (docs/decisions/2026-11-22-wind-water-biogas-cooking.md). */
public final class OtherOptionsPage {

    private final Result r;
    private final ReportFormat f;
    private final ReportFormat usd;

    public OtherOptionsPage(Result result, ReportFormat format, ReportFormat usdFormat) {
        this.r = result;
        this.f = format;
        this.usd = usdFormat;
    }

    /**
     * Only the small wind turbine, under its number in the ranking: in the report only ranked options get a page
     * (Gál Timea, 2026-11-22); the others are named with the reason on page 1.
     */
    public String windPage(String title) {
        StringBuilder b = new StringBuilder("<h1>").append(esc(title)).append("</h1>");
        wind(b);
        roofTurbine(b);
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        List<String> n = notes();
        if (!n.isEmpty()) b.append("<p class=\"small\">").append(esc(n.get(0))).append("</p>");
        return b.append("</div>").toString();
    }

    public String html() {
        StringBuilder b = new StringBuilder("<h1>Wind, water, biogas and cooking</h1>");
        b.append("<p class=\"sub\">Options that fit only some places: a small wind turbine, a small water turbine on a ")
                .append("stream, gas from your animals’ manure, and cleaner cooking.</p>");
        wind(b);
        roofTurbine(b);
        hydro(b);
        biogas(b);
        cooking(b);
        b.append("<h2>How it was worked out</h2><div class=\"notes\">");
        for (String n : notes()) b.append("<p class=\"small\">").append(esc(n)).append("</p>");
        return b.append("</div>").toString();
    }

    // ------------------------------------------------------------------ wind

    private void wind(StringBuilder b) {
        WindResult w = r.wind();
        b.append("<h2>Small wind turbine</h2>");
        if (w.status() != OtherOptions.WindStatus.SHOWN) {
            box(b, switch (w.status()) {
                case NOT_OWNER -> "Not shown: it needs the owner’s agreement, and you said the home is rented or shared.";
                case NO_WIND_DATA -> "Not assessed: there was no wind data for this place.";
                case TOO_LITTLE_WIND -> "Not recommended: about " + f.speed(w.hub().speedMs()) + " at a "
                        + f.roundLength(Resources.TOWER_M) + " tower here, below " + f.speed(Wind.POSSIBLE_MS) + ".";
                case NO_LAND -> "Not shown: a turbine on a " + f.roundLength(Resources.TOWER_M) + " tower needs open land "
                        + "of about " + f.area(Wind.MIN_LAND_M2) + " (an acre), and a spot at least "
                        + f.roundLength(OtherOptions.WIND_SETBACK_M) + " from every side of it.";
                case NO_ROOM -> "Not shown: " + noRoom(Wind.FIVE_KW) + " " + SMALL_TOO;
                case SHELTERED -> "Not shown: " + sheltered(Wind.FIVE_KW) + " They slow and stir up the wind. " + SMALL_TOO;
                case SHOWN -> "";
            });
            countryRules(b, w);
            return;
        }
        ReportFormat m = money(w.currency());
        List<String[]> rows = new ArrayList<>();
        if (w.larger() != null) {
            box(b, "A 5" + NBSP + "kW turbine does not fit: " + (w.larger() == OtherOptions.WindStatus.SHELTERED
                    ? sheltered(Wind.FIVE_KW) : noRoom(Wind.FIVE_KW)) + " A smaller 1" + NBSP + "kW one does; it makes less.");
        }
        rows.add(new String[]{"Turbine", f.whole(w.turbine().kw()) + NBSP + "kW on a " + len(w.turbine().towerM())
                + " tower; the wind at the top about " + f.speed(w.hub().speedMs())
                + (w.hub().verdict() == Wind.Verdict.GOOD ? " (good)" : " (possible: measure for a year first)")});
        rows.add(new String[]{Installers.PRICE + " (our estimate)", m.moneyRange(w.price().low(), w.price().high())});
        rows.add(new String[]{"Electricity a year", "about " + f.whole(round10(w.kwhYear().typical())) + NBSP + "kWh ("
                + f.whole(round10(w.kwhYear().low())) + "–" + f.whole(round10(w.kwhYear().high())) + ")"});
        rows.add(new String[]{"Used in your home", "about " + f.whole(round10(w.usedKwh().typical())) + NBSP
                + "kWh; the rest goes to the grid unpaid"});
        rows.add(new String[]{"Saves a year", w.saving() == null ? "not known without your electricity price"
                : "about " + f.money(ReportFormat.rounded(w.saving().typical()))});
        rows.add(new String[]{"Pays back in", payback(w.paybackYears(), w.saving())});
        rows.add(new String[]{"Money after 20 years", net(w.netCash20())});
        rows.add(new String[]{"CO₂ avoided a year", "about " + f.mass(w.co2SavedKg())});
        rows.add(new String[]{"Your work", "a yearly check of the blades, bolts and brake; a permit and the neighbours "
                + "(noise) first"});
        table(b, rows);
        countryRules(b, w);
    }

    /** A length as said in the report: "30 m", "16.8 m". */
    private String len(double m) {
        return Math.abs(m - Math.rint(m)) < 1e-9 ? f.roundLength(m) : f.length(m);
    }

    /** "no free spot on your plot is 30 m from every side of it (one and a half times its 20 m tower)." */
    private String noRoom(Wind.Turbine t) {
        return "no free spot on your plot is " + len(Wind.setbackM(t.towerM())) + " from every side of it (one and a "
                + "half times the " + len(t.towerM()) + " tower of a " + f.whole(t.kw()) + NBSP + "kW turbine).";
    }

    /** "a 5 kW turbine on its 20 m tower must stand 10 m above anything within 150 m, and ..." */
    private String sheltered(Wind.Turbine t) {
        return "a " + f.whole(t.kw()) + NBSP + "kW turbine on its " + len(t.towerM()) + " tower must stand "
                + f.roundLength(Wind.CLEARANCE_M) + " above anything within " + f.roundLength(Wind.CLEARANCE_RADIUS_M)
                + ", and every free spot on your plot far enough from its sides has a building or tree taller than "
                + len(Wind.tallestAroundM(t.towerM())) + " that close.";
    }

    static final String SMALL_TOO = "A smaller 1 kW turbine on its lower tower does not fit either.";

    /**
     * How the spot was checked, said under the turbine whenever the land was looked at; each country's and town's own
     * rules (distances from homes, roads and power lines, noise, permits) are coming soon (Gál Timea, 2026-12-04).
     */
    private void countryRules(StringBuilder b, WindResult w) {
        var s = w.status();
        if (s != OtherOptions.WindStatus.SHOWN && s != OtherOptions.WindStatus.NO_LAND
                && s != OtherOptions.WindStatus.NO_ROOM && s != OtherOptions.WindStatus.SHELTERED) return;
        Wind.Turbine big = Wind.FIVE_KW, small = Wind.ONE_KW;
        b.append("<p class=\"small\">").append(esc(HOW_CHECKED
                .replace("{d5}", len(Wind.setbackM(big.towerM()))).replace("{t5}", len(big.towerM()))
                .replace("{d1}", len(Wind.setbackM(small.towerM()))).replace("{t1}", len(small.towerM()))
                .replace("{above}", f.roundLength(Wind.CLEARANCE_M))
                .replace("{r}", f.roundLength(Wind.CLEARANCE_RADIUS_M))
                .replace("{h5}", len(Wind.tallestAroundM(big.towerM())))
                .replace("{h1}", len(Wind.tallestAroundM(small.towerM()))))).append("</p>");
        b.append("<p class=\"small\">").append(esc(COUNTRY_RULES)).append("</p>");
    }

    static final String HOW_CHECKED = "How we checked the place: on the plot you drew, a turbine needs a free spot at "
            + "least one and a half times its tower from every side of the plot ({d5} for a 5 kW turbine on a {t5} tower, "
            + "{d1} for a 1 kW one on a {t1} tower), and it must stand {above} above anything within {r}: nothing there "
            + "taller than {h5} (or {h1} for the 1 kW one), counting the buildings and trees the map shows, what you "
            + "marked, and your own house. The 5 kW turbine is tried first. These are our energy expert's rules, from the "
            + "US Department of Energy's advice. Without a drawn plot, the 5 kW one needs about an acre of open land.";

    static final String COUNTRY_RULES = "Your country's and town's own rules (distances from homes, roads and power "
            + "lines, noise limits, permits): coming soon. Ask your local authority before buying.";

    /**
     * Why no turbine on the roof of the house, said every time, as people often ask (Gál Timea,
     * 2026-12-03): on and between buildings the wind is slowed and stirred up. In the Energy Saving
     * Trust's UK field trial (2008–09), building-mounted turbines in towns and suburbs made under
     * 75 kWh per m² of rotor area a year, most of them under 25 [James et al., "Implications of the
     * UK field trial of building mounted horizontal axis micro-wind turbines", Energy Policy, 2010].
     */
    private void roofTurbine(StringBuilder b) {
        b.append("<p class=\"small\">").append(esc(ROOF_TURBINE)).append("</p>");
    }

    static final String ROOF_TURBINE = "A turbine on the roof of the house is not offered: on and between buildings the wind "
            + "is slowed and stirred up. In a UK field trial, roof turbines in towns made very little, most under 25 kWh "
            + "a year for each m² their blades sweep (Energy Saving Trust, 2008–09).";

    // ------------------------------------------------------------------ water

    private void hydro(StringBuilder b) {
        HydroResult h = r.hydro();
        b.append("<h2>Small water turbine</h2>");
        if (h.status() != OtherOptions.HydroStatus.SHOWN) {
            box(b, h.status() == OtherOptions.HydroStatus.NOT_OWNER
                    ? "Not shown: it needs the owner’s agreement, and you said the home is rented or shared."
                    : "Not possible here: see the water row of the resource table.");
            return;
        }
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Power, all year", "about " + f.whole(Math.round(h.powerW() / 10) * 10) + NBSP
                + "W, from the driest month’s flow"});
        rows.add(new String[]{"Electricity a year", "about " + f.whole(round10(h.kwhYear())) + NBSP + "kWh if it runs all the time"});
        rows.add(new String[]{"Worth a year", h.worthAtMost() == null ? "not known without your electricity price"
                : "at most about " + f.money(ReportFormat.rounded(h.worthAtMost())) + ", if your home uses all of it"});
        rows.add(new String[]{"Price", "depends on the site, " + Installers.SOON_SHORT + " (the pipe alone is 30–50% of the cost)"});
        // The common rows, until the site's price is known (Gál Timea, 2026-12-05).
        rows.add(new String[]{"Pays back in", NewUsesPage.SOON});
        rows.add(new String[]{"Money after 20 years", NewUsesPage.SOON});
        rows.add(new String[]{"CO₂ avoided a year", NewUsesPage.SOON});
        rows.add(new String[]{"Your work", "keep the intake clear of leaves and debris, often in autumn; a water-use "
                + "permit first"});
        table(b, rows);
    }

    // ------------------------------------------------------------------ biogas

    private void biogas(StringBuilder b) {
        BiogasResult g = r.biogas();
        b.append("<h2>Biogas from manure</h2>");
        if (g.status() != OtherOptions.BiogasStatus.SHOWN) {
            box(b, switch (g.status()) {
                case NOT_OWNER -> "Not shown: it needs the owner’s agreement, and you said the home is rented or shared.";
                case NO_COOKING -> "Not assessed: the gas is for cooking, and cooking was not among what you want to power.";
                case NOT_ENOUGH_MANURE -> "Not possible: a digester needs at least "
                        + f.mass(Eligibility.MIN_MANURE_KG_PER_DAY) + " of manure a day (3–5 cattle or 8–12 pigs)"
                        + (g.manureKgPerDay() > 0 ? "; your animals give about " + f.mass(g.manureKgPerDay()) : "") + ".";
                case SHOWN -> "";
            });
            return;
        }
        ReportFormat m = money(g.currency());
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Gas a day", "about " + f.number(g.m3PerDay().typical(), 1) + NBSP + "m³ from about "
                + f.mass(g.manureKgPerDay()) + " of manure"});
        rows.add(new String[]{"Energy a year", "about " + f.whole(round10(g.kwhYear().typical())) + NBSP + "kWh ("
                + f.whole(round10(g.kwhYear().low())) + "–" + f.whole(round10(g.kwhYear().high())) + ")"});
        rows.add(new String[]{"Your cooking", g.cookingNeedKwh() == null
                ? "enough for the cooking of about " + f.whole(Math.floor(g.kwhYear().typical() / 200)) + " people (we do "
                + "not know how many live with you)"
                : "about " + f.whole(round10(g.cookingNeedKwh().typical())) + NBSP + "kWh of gas a year; "
                + (g.kwhYear().typical() >= g.cookingNeedKwh().typical() ? "the biogas covers it, the rest is not counted"
                : "the biogas covers about " + f.whole(100 * g.kwhYear().typical() / g.cookingNeedKwh().typical()) + "%")});
        rows.add(new String[]{"Price", "the digester is building work: " + Installers.SOON_SHORT});
        rows.add(new String[]{"Saves a year", g.saving() == null ? "not known (" + (g.cookingNeedKwh() == null
                ? "how many people cook" : "your cooking fuel’s price") + ")"
                : "about " + f.money(ReportFormat.rounded(g.saving().typical())) + ", instead of "
                + SituationPage.name(g.replaces()).toLowerCase()});
        rows.add(new String[]{"Pays back in", "– (needs the digester’s price)"});
        rows.add(new String[]{"Money after 20 years", net(g.netCash20())});
        if (g.saving() != null) rows.add(new String[]{"CO₂ avoided a year", "about " + f.mass(g.co2SavedKg())});
        rows.add(new String[]{"Your work", "feeding it every day, about 20–40 minutes; the slurry is a good fertiliser"});
        table(b, rows);
    }

    // ------------------------------------------------------------------ cooking

    private void cooking(StringBuilder b) {
        CookingResult c = r.cooking();
        b.append("<h2>Cleaner cooking</h2>");
        if (c.status() != OtherOptions.CookingStatus.SHOWN) {
            box(b, "Not assessed: cooking was not among what you want to power.");
            return;
        }
        switch (c.today()) {
            case GAS -> {
                List<String[]> rows = new ArrayList<>();
                rows.add(new String[]{"Instead of the gas hob", "an induction hob and an electric pressure cooker: "
                        + "no flame or fumes in the kitchen, and less energy for the same meals"});
                if (c.gasKwh() != null) {
                    rows.add(new String[]{"Energy a year", "about " + f.whole(round10(c.gasKwh().typical())) + NBSP
                            + "kWh of gas now, about " + f.whole(round10(c.electricKwh().typical())) + NBSP
                            + "kWh of electricity instead"});
                    rows.add(new String[]{"Running cost against today", c.savingYear() == null ? "not known without your prices"
                            : c.savingYear() >= 0 ? "about " + f.money(ReportFormat.rounded(c.savingYear())) + " a year less"
                            : "about " + f.money(ReportFormat.rounded(-c.savingYear())) + " a year more"});
                    rows.add(new String[]{"CO₂ avoided a year", c.co2SavedKg() >= 0 ? "about " + f.mass(c.co2SavedKg())
                            : "about " + f.mass(-c.co2SavedKg()) + " more"});
                } else {
                    rows.add(new String[]{"Energy a year", "not known: we do not know how many people live with you"});
                }
                rows.add(new String[]{"Price", "not researched yet: compare hobs in local shops; induction needs pans "
                        + "a magnet sticks to"});
                table(b, rows);
            }
            case FIREWOOD_HOT -> box(b, "Cooking on wood: an improved stove uses much less wood and smoke; bottled gas "
                    + "(LPG) or an electric pressure cooker, where the electricity is reliable, have no smoke at all.");
            case OTHER -> box(b, "You seem to cook with electricity already: an electric pressure cooker or a slow "
                    + "cooker can cut the energy for cooking a lot.");
        }
    }

    // ------------------------------------------------------------------ shared

    private ReportFormat money(String currency) {
        return currency != null && !currency.equals(f.currencyCode()) ? usd : f;
    }

    private String payback(Range years, Range saving) {
        if (saving == null) return "–";
        if (years == null) {
            return saving.typical() <= 0 ? "never: it saves nothing" : "more than " + Payback.YEARS + " years";
        }
        return "about " + f.whole(years.typical()) + " years (" + f.whole(Math.floor(years.low())) + "–"
                + (years.high() >= Payback.YEARS ? Payback.YEARS + "+" : f.whole(Math.ceil(years.high()))) + ")";
    }

    private String net(Double v) {
        return v == null ? "–" : (v < 0 ? "−" : "+") + f.money(ReportFormat.rounded(Math.abs(v)));
    }

    private static double round10(double v) {
        return Math.round(v / 10) * 10;
    }

    private static void box(StringBuilder b, String text) {
        b.append("<div class=\"box\"><b>").append(esc(text)).append("</b></div>");
    }

    private static void table(StringBuilder b, List<String[]> rows) {
        b.append("<table class=\"data\"><tbody>");
        for (String[] row : rows) {
            b.append("<tr><td class=\"lbl\">").append(esc(row[0])).append("</td><td>").append(esc(row[1])).append("</td></tr>");
        }
        b.append("</tbody></table>");
    }

    List<String> notes() {
        List<String> out = new ArrayList<>();
        if (r.wind().status() == OtherOptions.WindStatus.SHOWN) {
            out.add("Wind: small turbines give on average " + pct(Wind.CAPACITY_FACTOR.typical()) + " of their full power "
                    + "over a year (measured " + pct(Wind.CAPACITY_FACTOR.low()) + "–" + pct(Wind.CAPACITY_FACTOR.high())
                    + "); the share used at home is taken as measured for solar panels without a battery, on the safe side. "
                    + "Price: the equipment only, our own estimate from cost guides (a 5 kW turbine with its controller and "
                    + "tower, €700–2,400 per kW), to be confirmed; no foundation or installation. " + Installers.TYPICAL + " " + Installers.SOON + " About "
                    + OtherOptions.LIFETIME_YEARS + " years.");
        }
        if (r.hydro().status() == OtherOptions.HydroStatus.SHOWN) {
            out.add("Water: about " + f.whole(Hydro.WATTS_PER_METRE_PER_LPS) + NBSP + "W per metre of drop per litre a "
                    + "second, with the flow of the driest month after the share left for nature; measure the flow and the "
                    + "drop on site before anything else.");
        }
        if (r.biogas().status() == OtherOptions.BiogasStatus.SHOWN) {
            out.add("Biogas: gas from each animal’s manure, about " + f.number(Biogas.KWH_PER_M3.typical(), 0) + NBSP
                    + "kWh per m³; it replaces the gas for cooking only ("
                    + (r.biogas().cookingNeedKwh() == null ? "about 200 kWh per person a year, expert"
                        : "about " + f.whole(r.biogas().cookingNeedKwh().typical()) + NBSP + "kWh a year for your household")
                    + "), the rest "
                    + "is not counted. The digester is building work, so its price is not in this report. "
                    + "We do not give an estimate of our own: its cost depends on the size, the "
                    + "ground, the local materials and wages, and whether you build part of it yourself, and can differ "
                    + "several times over, so a guess could mislead your decision. " + Installers.SOON + " About " + OtherOptions.LIFETIME_YEARS + " years. In cold "
                    + "winters it gives less gas unless kept warm.");
        }
        if (r.cooking().gasKwh() != null) {
            out.add(r.cooking().byHousehold()
                    // KAN-340 (Gál Timea, 2026-12-20): the household bands, gas × 200 ÷ 150.
                    ? "Cooking: about " + f.whole(r.cooking().electricKwh().typical()) + NBSP + "kWh of electricity or "
                      + f.whole(r.cooking().gasKwh().typical()) + NBSP + "kWh of gas a year, by how often you cook and how "
                      + "many you are (our estimate from measured European homes, about 475–570 kWh of electricity a year "
                      + "in the UK and France; gas a third more, as the expert's 200 kWh against 150 a person), at your own prices."
                    : "Cooking: about 200 kWh of gas or 150 kWh of electricity per person a year (expert), at your own prices.");
        }
        if (usedUsd()) out.add("There is no exchange rate for your currency, so prices are in US dollars.");
        out.add("Upkeep is described, not counted in the money. Prices rise " + f.whole(Payback.PRICE_GROWTH * 100)
                + "% a year (an assumption).");
        return out;
    }

    private boolean usedUsd() {
        String c = r.wind().currency() != null ? r.wind().currency() : r.biogas().currency();
        return c != null && !c.equals(f.currencyCode());
    }

    private String pct(double share) {
        return f.whole(share * 100) + "%";
    }
}
