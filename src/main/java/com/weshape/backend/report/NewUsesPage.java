package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The uses ticked as new that the options do not cover yet (Gál Timea, 2026-12-05): charging a car and pumping
 * water. What the person told us is shown, and what can already be worked out (a tank for three days, a pump's
 * electricity from its power and hours); the rest waits for the engineer's figures and says "coming soon".
 */
public final class NewUsesPage {

    /** What a row says until the engineer's figures are in. */
    static final String SOON = "coming soon";

    /** The tank holds this many days of water, as a reserve (Gál Timea, 2026-12-05). */
    static final int TANK_DAYS = 3;

    /** The cost of a drive is given for this distance, about a day's driving (Gál Timea, 2026-12-05). */
    static final int DRIVE_KM = 60;

    private final JsonNode a;
    private final ReportFormat f;

    public NewUsesPage(JsonNode answers, ReportFormat format) {
        this.a = answers;
        this.f = format;
    }

    /** Null when neither a car nor pumping is a use. */
    public String html() {
        Set<String> uses = new HashSet<>();
        for (JsonNode u : a.path("uses")) uses.add(u.asText());
        boolean car = uses.contains("car") && a.path("carHave").asBoolean(false);
        boolean pump = uses.contains("pumping");
        if (!car && !pump) return null;
        StringBuilder b = new StringBuilder("<h1>Charging the car and pumping water</h1>");
        b.append("<p class=\"sub\">New uses you told us about. What we can already work out is shown; the rest ")
                .append("comes with the next update of the calculations.</p>");
        if (car) car(b);
        if (pump) pump(b);
        return b.toString();
    }

    private void car(StringBuilder b) {
        b.append("<h2>Charging the car</h2>");
        List<String[]> rows = new ArrayList<>();
        JsonNode km = a.get("carKmYear");
        if (km != null && km.isNumber()) rows.add(new String[]{"Your driving", "about " + f.distance(km.asDouble()) + " a year"});
        String where = switch (a.path("carCharge").asText("")) {
            case "home" -> "at home";
            case "elsewhere" -> "elsewhere (at work, on the road)";
            case "mixed" -> "at home and elsewhere, about half each";
            default -> null;
        };
        if (where != null) rows.add(new String[]{"Charged", where});
        rows.add(new String[]{"Charged from your own system", SOON + " (the share, in %)"});
        rows.add(new String[]{"Cost of " + f.distance(DRIVE_KM) + " today", SOON});
        rows.add(new String[]{"Cost of " + f.distance(DRIVE_KM) + " with the system", SOON});
        table(b, rows);
    }

    private void pump(StringBuilder b) {
        b.append("<h2>Pumping water</h2>");
        List<String[]> rows = new ArrayList<>();
        String source = switch (a.path("pumpSource").asText("")) {
            case "well" -> "a well or borehole";
            case "surface" -> "a river, lake or pond";
            case "tank" -> "a tank or cistern";
            default -> null;
        };
        if (source != null) rows.add(new String[]{"Water from", source});
        JsonNode depth = a.get("pumpDepthM");
        if (depth != null && depth.isNumber()) rows.add(new String[]{"Lifted", "about " + f.length(depth.asDouble())});
        JsonNode litres = a.get("pumpLitresDay");
        if (litres != null && litres.isNumber() && litres.asDouble() > 0) {
            double day = litres.asDouble();
            rows.add(new String[]{"Water needed", "about " + f.litres(day) + " a day"});
            // Rounded up to the next 100 L: tanks are sold in such sizes.
            double tank = Math.ceil(day * TANK_DAYS / 100) * 100;
            rows.add(new String[]{"Storage tank", "about " + f.litres(tank) + ", " + TANK_DAYS + " days of water in reserve"});
        } else {
            rows.add(new String[]{"Water needed", "not given"});
        }
        JsonNode w = a.get("pumpWatts"), h = a.get("pumpHours");
        if (a.path("pumpByPower").asBoolean(false) && w != null && w.isNumber() && h != null && h.isNumber()) {
            double kwhYear = w.asDouble() * h.asDouble() * 365 / 1000;
            rows.add(new String[]{"Electricity for the pump", "about " + f.whole(Math.round(kwhYear / 10) * 10)
                    + " kWh a year (" + f.whole(w.asDouble()) + " W, " + f.number(h.asDouble(), 1) + " hours a day)"});
        } else {
            rows.add(new String[]{"Electricity for the pump", SOON});
        }
        rows.add(new String[]{"Pump and panels to run it", SOON});
        table(b, rows);
    }

    private static void table(StringBuilder b, List<String[]> rows) {
        b.append("<table class=\"data\"><tbody>");
        for (String[] row : rows) {
            b.append("<tr><td class=\"lbl\">").append(esc(row[0])).append("</td><td>").append(esc(row[1])).append("</td></tr>");
        }
        b.append("</tbody></table>");
    }
}
