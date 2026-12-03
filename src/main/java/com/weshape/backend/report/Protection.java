package com.weshape.backend.report;

import com.weshape.backend.protect.ProtectedData;
import com.weshape.backend.protect.ProtectedData.Area;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * Protected areas in the report (Gál Timea, 2026-12-01). For a small water turbine, a small wind turbine, a ground-source
 * heat pump and biogas:
 * <ul>
 *   <li>the home inside a strict protected area (Natura 2000, a national park, a nature reserve...): the option is left
 *       out of the ranking, and the last pages say why, and where it would have stood;</li>
 *   <li>within {@value ProtectedData#NEAR_M} m of one, or inside a landscape protection (IUCN V/VI): it stays ranked,
 *       with a warning under the ranking.</li>
 * </ul>
 * A ground-source heat pump also gets the drilling note: water-protection zones and drilling permits have no map.
 */
final class Protection {

    /** The names the ranking gives these options (Ranking, HeatPumpPage.title). */
    static final String HYDRO_NAME = "Small water turbine";
    static final String BIOGAS_NAME = "Biogas from manure";
    static final String GROUND_NAME = "Ground-source heat pump";

    /** The options the check applies to, by their names in the ranking, and how a sentence calls them. */
    static final Map<String, String> CONCERNED = Map.of(Ranking.WIND_NAME, "a small wind turbine",
            HYDRO_NAME, "a small water turbine", GROUND_NAME, "a ground-source heat pump", BIOGAS_NAME, "a biogas plant");

    /** One option left out, with the area and where it would have stood (null when it was not ranked). */
    record Out(String option, Area area, Integer wouldHaveRanked) {
    }

    /** One option kept, with the area near it (or the landscape protection it is in). */
    record Near(String option, Area area) {
    }

    /**
     * @param considered  the concerned options the report looked at (ranked or not)
     * @param unavailable the check could not be made
     */
    record Effect(Ranking.Result ranking, List<Out> left, List<Near> near, Set<String> considered,
                  ProtectedData.Check check, boolean unavailable, boolean groundHeatPump) {

        /** The warning under the ranking table, or "" when nothing is near. */
        String rankingNote() {
            if (near.isEmpty()) return "";
            StringBuilder b = new StringBuilder("<div class=\"box\"><b>")
                    .append(esc("Close to a protected area")).append("</b>");
            for (Near n : near) {
                b.append("<p class=\"small\">").append(esc(n.option() + ": " + where(n.area()) + ". "
                        + "It stays in the ranking, but ask the environmental agency before you plan it: "
                        + "a permit may be needed, or refused.")).append("</p>");
            }
            return b.append("</div>").toString();
        }

        /** The page near the end, or null when no concerned option was looked at. */
        String page() {
            if (considered.isEmpty() || check == null && !unavailable) return null;
            StringBuilder b = new StringBuilder("<h1>Protected areas and permits</h1>");
            b.append("<p class=\"sub\">").append(esc("Water turbines, wind turbines, boreholes and biogas often need "
                    + "an environmental permit. Here is what we found around your home.")).append("</p>");
            if (unavailable) {
                b.append("<div class=\"box\">").append(esc("The protected areas could not be checked this time. "
                        + "Ask the environmental agency whether your land is in or near a protected area before you "
                        + "plan a water turbine, a wind turbine, a borehole or a biogas plant.")).append("</div>");
            } else {
                if (!left.isEmpty()) {
                    b.append("<h2>").append(esc("Left out because of a protected area")).append("</h2>");
                    b.append("<table class=\"data\"><thead><tr><th>Option</th><th>Why it is not in the ranking</th>")
                            .append("</tr></thead><tbody>");
                    for (Out o : left) {
                        String why = "Your home is " + where(o.area()) + ". There, " + CONCERNED.get(o.option())
                                + " is usually not permitted, or only with a special environmental permit, "
                                + "so we left it out of the ranking.";
                        if (o.wouldHaveRanked() != null) {
                            why += " Without the protected area it would have been number " + o.wouldHaveRanked()
                                    + " in the ranking.";
                        }
                        b.append("<tr><td><b>").append(esc(o.option())).append("</b></td><td>").append(esc(why))
                                .append("</td></tr>");
                    }
                    b.append("</tbody></table>");
                }
                if (!near.isEmpty()) {
                    b.append("<h2>").append(esc("In the ranking, but close to a protected area")).append("</h2>");
                    b.append("<table class=\"data\"><thead><tr><th>Option</th><th>Protected area</th></tr></thead><tbody>");
                    for (Near n : near) {
                        b.append("<tr><td><b>").append(esc(n.option())).append("</b></td><td>")
                                .append(esc(cap(where(n.area())) + ". Ask the environmental agency before you plan it."))
                                .append("</td></tr>");
                    }
                    b.append("</tbody></table>");
                }
                if (left.isEmpty() && near.isEmpty()) {
                    b.append("<div class=\"box\">").append(esc("We found no protected area at your home or within "
                            + Math.round(ProtectedData.NEAR_M / 1000) + " km of it.")).append("</div>");
                }
                if (check != null && !check.complete()) { // outside full official coverage (Gál Timea, 2026-12-03)
                    b.append("<div class=\"box\"><b>").append(esc("Ask the environmental authority"))
                            .append("</b><p>").append(esc("Where your home is, our map of protected areas may be "
                            + "incomplete. The official answer comes from the environmental authority: ask them "
                            + "whether your land is in or near a protected area before you plan a water turbine, "
                            + "a wind turbine, a borehole or a biogas plant.")).append("</p></div>");
                }
            }
            if (groundHeatPump) {
                b.append("<h2>").append(esc("Before drilling for a ground-source heat pump")).append("</h2>");
                b.append("<p>").append(esc("This report does not check the protection zones around wells and springs, "
                        + "or the local drilling rules: there is no map of them. Boreholes usually need a permit from the "
                        + "water authority (in Romania: Apele Române), and deep ones also from the mining authority. "
                        + "Ask your town hall, through the planning certificate, whether your land has restrictions, "
                        + "before you pay for drilling.")).append("</p>");
            }
            if (unavailable) return b.toString(); // nothing was checked, so no source to name
            String sources;
            if (check != null && check.national() != null) { // official national data (PAD-US...)
                sources = "Checked against: " + check.national() + ".";
            } else if (check != null && !check.eea()) { // built without the EEA data (its server was down)
                sources = "Checked against: " + ProtectedData.SOURCE_OSM + ". This map may miss protected areas: "
                        + "the official European data could not be included this time.";
            } else {
                sources = "Checked against: " + (check != null ? check.eeaSource() : ProtectedData.SOURCE_EEA)
                        + (check != null && !check.complete() ? "; " + ProtectedData.SOURCE_OSM
                        + ". Outside the countries the European Environment Agency covers in full, the map may miss "
                        + "areas." : ".");
            }
            b.append("<p class=\"small\">").append(esc(sources
                    + " For general information only: the official answer comes from the environmental authority."))
                    .append("</p>");
            return b.toString();
        }
    }

    /** Applies the check to the ranking. */
    static Effect apply(Ranking.Result r, ProtectedData.Check check, boolean unavailable) {
        Set<String> considered = new LinkedHashSet<>();
        for (String name : names(r)) if (CONCERNED.containsKey(name)) considered.add(name);
        boolean ground = considered.contains(GROUND_NAME);
        if (check == null || considered.isEmpty()) {
            return new Effect(r, List.of(), List.of(), considered, check, unavailable, ground);
        }
        Area strict = check.strictInside();
        List<Out> left = new ArrayList<>();
        List<Near> near = new ArrayList<>();
        Map<String, Integer> rankBefore = new LinkedHashMap<>();
        for (String name : considered) rankBefore.put(name, r.rank(name));
        if (strict != null) {
            for (String name : considered) left.add(new Out(name, strict, rankBefore.get(name)));
            return new Effect(r.without(considered), left, near, considered, check, unavailable, ground);
        }
        Area closest = !check.inside().isEmpty() ? check.inside().get(0) // a landscape protection
                : check.near().isEmpty() ? null : check.near().get(0);
        if (closest != null) {
            for (String name : considered) near.add(new Near(name, closest));
        }
        return new Effect(r, left, near, considered, check, unavailable, ground);
    }

    private static List<String> names(Ranking.Result r) {
        List<String> out = new ArrayList<>();
        r.candidates().forEach(c -> out.add(c.name()));
        r.needsPrice().forEach(l -> out.add(l.name()));
        r.notRecommended().forEach(l -> out.add(l.name()));
        return out;
    }

    /** "inside the Natura 2000 site “Apuseni” (ROSCI0002)", "600 m from the national park “Retezat”". */
    static String where(Area a) {
        String kind = switch (a.source()) {
            case NATURA_2000 -> "the Natura 2000 site";
            case NATIONAL -> a.strict() ? "the nationally protected area" : "the landscape protection area";
            case OPENSTREETMAP -> a.strict() ? "the protected area" : "the landscape protection area";
            case COUNTRY -> a.strict() ? "the protected area" : "the partly protected public land";
        };
        String name = a.name() == null ? "" : " “" + a.name() + "”";
        String code = a.code() == null || a.code().isBlank() || a.source() == ProtectedData.Source.OPENSTREETMAP
                ? "" : " (" + a.code() + ")";
        String at = a.inside() ? "inside " : (a.distanceM() < 100 ? "less than 100 m" : roundM(a.distanceM()) + " m") + " from ";
        return at + kind + name + code;
    }

    private static int roundM(int m) {
        return (int) (Math.round(m / 50.0) * 50);
    }

    private static String cap(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
