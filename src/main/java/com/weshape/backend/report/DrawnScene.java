package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.RoofPlanes;
import com.weshape.backend.calc.Shading;

import java.util.ArrayList;
import java.util.List;

/**
 * The person's building and what is around it, as drawn in the app (Gál Timea, 2026-11-30), in metres
 * east and north of the middle of their building's corners (as the app places what is on the
 * roof): their building's outline and height, and what can shade it (the buildings and trees of
 * the map that are still there, with the heights the person gave, and what they marked new).
 */
public record DrawnScene(List<double[]> ring, double heightM, String mainId, List<Shading.Obstacle> obstacles,
                         Shading.Obstacle own) {

    static final double M_PER_DEG = 111_195;
    /** A tree the map gives no height: 8 m (as the app draws it). */
    static final double TREE_M = 8;
    /** A building the map gives no height: 7 m (as the app draws it). */
    static final double BUILDING_M = 7;

    /** The scene, or null when the app chose no building of theirs. */
    public static DrawnScene of(JsonNode a) {
        JsonNode main = null;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false)) main = b;
        }
        if (main == null) return null;
        List<double[]> lonLat = lonLat(main.path("outline"));
        if (lonLat.size() < 3) return null;
        Local at = Local.of(lonLat);
        List<double[]> ring = RoofPlanes.metres(lonLat);
        double height = main.path("heightM").asDouble(BUILDING_M);

        List<Shading.Obstacle> obstacles = new ArrayList<>();
        int buildings = 0, trees = 0;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false) || b.path("gone").asBoolean(false)) continue;
            if ("tree".equals(b.path("kind").asText())) {
                if (!b.path("lat").isNumber() || !b.path("lon").isNumber()) continue;
                trees++;
                double[] p = at.xy(b.path("lat").asDouble(), b.path("lon").asDouble());
                obstacles.add(Shading.Obstacle.tree("tree " + trees, p[0], p[1], b.path("heightM").asDouble(TREE_M)));
            } else {
                List<double[]> r = new ArrayList<>();
                for (double[] p : lonLat(b.path("outline"))) r.add(at.xy(p[1], p[0]));
                if (r.size() < 3) continue;
                buildings++;
                obstacles.add(Shading.Obstacle.block("building " + buildings, r, b.path("heightM").asDouble(BUILDING_M)));
            }
        }
        marked(a, at, obstacles);
        Shading.Obstacle own = Shading.Obstacle.block("your own building", ring, height);
        return new DrawnScene(ring, height, main.path("id").asText(""), List.copyOf(obstacles), own);
    }

    /** What the person marked new around their building: buildings and other things, single trees, rows and groups of trees. */
    private static void marked(JsonNode a, Local at, List<Shading.Obstacle> out) {
        int n = 0;
        for (JsonNode t : a.path("things")) {
            n++;
            String kind = t.path("newKind").asText("");
            List<double[]> latLon = new ArrayList<>();
            for (JsonNode c : t.path("newOutline")) {
                if (c.isArray() && c.size() == 2) latLon.add(new double[] {c.get(0).asDouble(), c.get(1).asDouble()});
            }
            double treeM = treeBand(t.path("newTreeHeight").asText(""));
            if ("tree".equals(kind)) {
                if (t.path("newLat").isNumber() && t.path("newLon").isNumber() && treeM > 0) {
                    double[] p = at.xy(t.path("newLat").asDouble(), t.path("newLon").asDouble());
                    out.add(Shading.Obstacle.tree("a tree you marked", p[0], p[1], treeM));
                }
                continue;
            }
            if ("treeRow".equals(kind) && latLon.size() == 2 && treeM > 0) {
                // A tree every 5 m along the line (as the app draws it).
                double[] p0 = at.xy(latLon.get(0)[0], latLon.get(0)[1]), p1 = at.xy(latLon.get(1)[0], latLon.get(1)[1]);
                double len = Math.hypot(p1[0] - p0[0], p1[1] - p0[1]);
                int count = Math.max(1, (int) Math.round(len / 5) + 1);
                for (int k = 0; k < count; k++) {
                    double f = count == 1 ? 0.5 : (double) k / (count - 1);
                    out.add(Shading.Obstacle.tree("a row of trees you marked", p0[0] + f * (p1[0] - p0[0]),
                            p0[1] + f * (p1[1] - p0[1]), treeM));
                }
                continue;
            }
            if (latLon.size() < 3) continue;
            List<double[]> turned = turned(latLon, t.path("newRotation").asDouble(0));
            double sLat = 0, sLon = 0;
            if (t.path("newShift").isArray() && t.path("newShift").size() == 2) {
                sLat = t.path("newShift").get(0).asDouble();
                sLon = t.path("newShift").get(1).asDouble();
            }
            List<double[]> ring = new ArrayList<>();
            for (double[] c : turned) ring.add(at.xy(c[0] + sLat, c[1] + sLon));
            double h = switch (kind) {
                case "building" -> t.path("newHeightM").asDouble(3);
                case "pool" -> 0;
                case "trees", "treeArea" -> treeM;
                default -> treeM > 0 ? treeM : 2;
            };
            if (h > 0) out.add(Shading.Obstacle.block("something you marked (" + kind + ")", ring, h));
        }
    }

    /** The app's tree heights, m. */
    static double treeBand(String band) {
        return switch (band) {
            case "low" -> 4;
            case "medium" -> 7.5;
            case "tall" -> 15;
            case "veryTall" -> 22;
            default -> 0;
        };
    }

    /** As the app turns what was marked: round its corners' middle, clockwise on the map. */
    static List<double[]> turned(List<double[]> latLon, double degrees) {
        if (degrees == 0 || latLon.size() < 3) return latLon;
        double cLat = 0, cLon = 0;
        for (double[] c : latLon) {
            cLat += c[0];
            cLon += c[1];
        }
        cLat /= latLon.size();
        cLon /= latLon.size();
        double k = Math.cos(Math.toRadians(cLat)), a = -Math.toRadians(degrees);
        List<double[]> out = new ArrayList<>();
        for (double[] c : latLon) {
            double x = (c[1] - cLon) * k, y = c[0] - cLat;
            double rx = x * Math.cos(a) - y * Math.sin(a), ry = x * Math.sin(a) + y * Math.cos(a);
            out.add(new double[] {cLat + ry, cLon + rx / k});
        }
        return out;
    }

    static List<double[]> lonLat(JsonNode outline) {
        List<double[]> out = new ArrayList<>();
        for (JsonNode p : outline) {
            if (p.isArray() && p.size() >= 2) out.add(new double[] {p.get(0).asDouble(), p.get(1).asDouble()});
        }
        if (out.size() > 1 && out.get(0)[0] == out.get(out.size() - 1)[0] && out.get(0)[1] == out.get(out.size() - 1)[1]) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    /** The scene's metres from degrees, as {@link #of} places it: round the middle of their building's corners. */
    static Local localOf(JsonNode a) {
        for (JsonNode b : a.path("around")) {
            if (!b.path("main").asBoolean(false)) continue;
            List<double[]> lonLat = lonLat(b.path("outline"));
            return lonLat.size() < 3 ? null : Local.of(lonLat);
        }
        return null;
    }

    /** Degrees to metres round one point. */
    record Local(double lon0, double lat0) {
        static Local of(List<double[]> lonLat) {
            double lon0 = 0, lat0 = 0;
            for (double[] p : lonLat) {
                lon0 += p[0];
                lat0 += p[1];
            }
            return new Local(lon0 / lonLat.size(), lat0 / lonLat.size());
        }

        double[] xy(double lat, double lon) {
            return new double[] {(lon - lon0) * M_PER_DEG * Math.cos(Math.toRadians(lat0)), (lat - lat0) * M_PER_DEG};
        }
    }

    /** Where something is from the building, for the report: "about 14 m to the south-west". */
    public static String whereFrom(Shading.Obstacle o) {
        double d = Math.hypot(o.cx(), o.cy());
        return "about " + Math.round(d) + " m to the " + RoofPlanes.compassName(Math.toDegrees(Math.atan2(o.cx(), o.cy())))
                .replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(java.util.Locale.ROOT);
    }
}
