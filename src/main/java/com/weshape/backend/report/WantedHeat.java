package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.HeatDemand;

/**
 * The basement and the attic: heated now, or wanted heated with the new system (KAN-215, decided with Gál Timea,
 * 2026-12-19, from the engineer's answers: docs/expert/2026-12-basement-attic-new-uses-engineer-answers.pdf).
 *
 * <ul>
 *   <li>A heated basement adds its area, losing heat through walls and floor against the ground: each of its m²
 *       counts as {@link HeatDemand#FX_GROUND} (0.6) of one of the home's [Engineer, 2026-12; EnEV 2001, Annex 1,
 *       Table 3].</li>
 *   <li>A heated attic adds its area, losing heat through the roof: each of its m² counts as one of the home's
 *       (TABULA b_tr 1.0) [Engineer, 2026-12: TABULA].</li>
 *   <li>What is wanted heated is compared as the same warm home both ways: its heat is added to today's heat, and
 *       to today's cost and CO₂ as if today's heating also heated it (Gál Timea, 2026-12-19).</li>
 * </ul>
 * The app sends the areas when the home was drawn ({@code livingM2}, {@code cellarM2}, {@code atticAreaM2}); answers
 * without them have no basement or attic counted.
 */
final class WantedHeat {

    static final double BASEMENT_WEIGHT = HeatDemand.FX_GROUND;
    static final double ATTIC_WEIGHT = 1.0;

    /** The areas of the drawn home, m², and how the basement and the attic are heated. */
    record Parts(double livingM2, double basementM2, double atticM2, String basementHeat, String atticHeat) {

        boolean basementNow() {
            return basementM2 > 0 && "now".equals(basementHeat);
        }

        boolean basementWanted() {
            return basementM2 > 0 && "want".equals(basementHeat);
        }

        boolean atticNow() {
            return atticM2 > 0 && "now".equals(atticHeat);
        }

        boolean atticWanted() {
            return atticM2 > 0 && "want".equals(atticHeat);
        }

        /** m² heated now. */
        double areaNow() {
            return livingM2 + (basementNow() ? basementM2 : 0) + (atticNow() ? atticM2 : 0);
        }

        /** The heated m² now, weighted by how much heat each loses: the home 1, a basement 0.6, an attic 1. */
        double weightNow(double floorFactor) {
            return livingM2 * floorFactor + (basementNow() ? BASEMENT_WEIGHT * basementM2 : 0)
                    + (atticNow() ? ATTIC_WEIGHT * atticM2 : 0);
        }
    }

    /**
     * What the new system would heat on top of today, kWh a year, and the heated areas, m².
     *
     * @param basementKwh the basement wanted heated; 0 when not
     * @param atticKwh    the attic wanted heated; 0 when not
     */
    record Wanted(double basementKwh, double atticKwh, double areaNowM2, double areaWantedM2) {
        double kwh() {
            return basementKwh + atticKwh;
        }
    }

    private WantedHeat() {
    }

    /** The drawn home's parts; null when the app did not send them (not drawn, or older answers). */
    static Parts parts(JsonNode a) {
        double living = a.path("livingM2").asDouble(0);
        if (!(living > 0)) return null;
        boolean cellar = a.path("cellar").asBoolean(false);
        return new Parts(living, cellar ? a.path("cellarM2").asDouble(0) : 0, a.path("atticAreaM2").asDouble(0),
                a.path("cellarHeat").asText(""), a.path("atticHeat").asText(""));
    }

    /**
     * The floor under the heated rooms: on the ground (no basement, or answers from before the basement was asked),
     * over an unheated basement whose ceiling is insulated or not (not known: not insulated, Gál Timea, 2026-12-19),
     * or over a heated one.
     */
    static HeatDemand.Floor floor(JsonNode a) {
        if (!a.path("cellar").asBoolean(false)) return HeatDemand.Floor.SLAB;
        if ("now".equals(a.path("cellarHeat").asText(""))) return HeatDemand.Floor.CELLAR_HEATED;
        String insulation = a.path("floorInsulation").asText("");
        return "insulated".equals(insulation) ? HeatDemand.Floor.CELLAR_INSULATED : HeatDemand.Floor.CELLAR_UNINSULATED;
    }

    /**
     * The basement and attic wanted heated, from today's heat: today's heat per weighted m² × their weighted m².
     * Null when nothing is wanted, or the areas are not known.
     */
    static Wanted wanted(JsonNode a, double heatNowKwh) {
        Parts p = parts(a);
        if (p == null || !(heatNowKwh > 0) || !(p.basementWanted() || p.atticWanted())) return null;
        double perM2 = heatNowKwh / p.weightNow(1);
        double basement = p.basementWanted() ? BASEMENT_WEIGHT * p.basementM2() * perM2 : 0;
        double attic = p.atticWanted() ? ATTIC_WEIGHT * p.atticM2() * perM2 : 0;
        double wantedM2 = (p.basementWanted() ? p.basementM2() : 0) + (p.atticWanted() ? p.atticM2() : 0);
        return new Wanted(basement, attic, p.areaNow(), p.areaNow() + wantedM2);
    }

    /** "YOUR HEATING TODAY": today's heat and cost, and with what is wanted heated, the same heated as today. */
    static String todayText(ReportFormat f, double heatToday, double costToday, String fuels, Wanted w,
                            double heatAll, double costAll) {
        String today = "About " + f.whole(heatToday) + ReportFormat.NBSP + "kWh of heat a year from " + fuels
                + ", costing about " + f.money(ReportFormat.rounded(costToday)) + " a year";
        if (w == null) return today;
        StringBuilder parts = new StringBuilder("the home " + f.whole(heatToday));
        if (w.basementKwh() > 0) parts.append(" + the basement ").append(f.whole(w.basementKwh()));
        if (w.atticKwh() > 0) parts.append(" + the attic ").append(f.whole(w.atticKwh()));
        String what = w.basementKwh() > 0 && w.atticKwh() > 0 ? "the basement and the attic"
                : w.basementKwh() > 0 ? "the basement" : "the attic";
        return today + ", for " + f.whole(w.areaNowM2()) + ReportFormat.NBSP + "m². With " + what
                + " you want to heat as well (" + f.whole(w.areaWantedM2()) + ReportFormat.NBSP + "m²): about "
                + f.whole(heatAll) + ReportFormat.NBSP + "kWh (" + parts + "), about "
                + f.money(ReportFormat.rounded(costAll)) + " a year if all of it were heated as today. The options "
                + "below heat all of it and are compared with that.";
    }
}
