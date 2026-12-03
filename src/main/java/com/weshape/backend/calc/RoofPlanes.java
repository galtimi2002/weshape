package com.weshape.backend.calc;

import java.util.ArrayList;
import java.util.List;

/**
 * The planes of a home's roof, from its outline on the map and the roof the person drew in the
 * app's 3D step (Gál Timea, 2026-11-30): how large each plane is and which way it faces, so the
 * rooftop solar no longer stands on the "small / medium / large" buttons and a compass answer.
 *
 * <p>The roof is taken over the whole outline, its ridge along the longer side of the smallest
 * rectangle round the outline (as the app draws it), every plane at the same pitch:
 * <ul>
 *   <li>gable: two halves, each half the outline, facing away from the ridge on either side;</li>
 *   <li>hip: two trapezoids along the ridge and two triangles at its ends; with one pitch the
 *       ends take W²/4 of the plan each, the sides the rest [geometry of an equal-pitch hip
 *       roof, scaled to the outline's area];</li>
 *   <li>gambrel (a barn roof): on each side a steep lower slope ({@link #GAMBREL_LOWER_DEG}) over
 *       {@link #GAMBREL_LOWER_SHARE} of the half-width and a shallow upper one ({@link #GAMBREL_UPPER_DEG});
 *       the panels go on the upper slopes only;</li>
 *   <li>Dutch gable: a hipped roof whose ends rise over {@link #DUTCH_HIP_SHARE} of the half-width, with a
 *       small gable above them: the ends are trapezoids, the sides take the rest;</li>
 *   <li>flat: one plane, facing nowhere.</li>
 * </ul>
 * A plane's area is its plan ÷ cos(pitch). What stands on the roof (a chimney, a roof window, a
 * dormer, other) is left out of the plane it stands on, with its room round it ({@link KeptFree}).
 */
public final class RoofPlanes {

    /**
     * A gambrel roof: the steep lower slope, the shallow upper one, and the share of the half-width under
     * the lower one [Estimate, for the engineer: the usual 60° and 30°] (Gál Timea, 2026-12-03). As in the app.
     */
    public static final double GAMBREL_LOWER_DEG = 60, GAMBREL_UPPER_DEG = 30, GAMBREL_LOWER_SHARE = 0.4;

    /** A Dutch gable roof: its hipped ends rise over this share of the half-width [Estimate, for the engineer]. */
    public static final double DUTCH_HIP_SHARE = 0.5;

    /** Metres per degree of latitude. */
    static final double M_PER_DEG = 111_195;

    /** The app's pitch buttons, degrees (an average roof until one is picked). */
    public static double pitchDeg(String pitch) {
        return switch (pitch == null ? "" : pitch) {
            case "low" -> 15;
            case "steep" -> 45;
            default -> 35;
        };
    }

    /**
     * One plane.
     *
     * @param areaM2     its area along the slope, less what stands on it
     * @param azimuthDeg the compass way it faces, downhill (0 north, 90 east …); NaN for a flat roof
     * @param things     what stands on it
     */
    public record Plane(double areaM2, double azimuthDeg, int things) {
        public boolean flat() {
            return Double.isNaN(azimuthDeg);
        }
    }

    /**
     * @param footprintM2  the outline's area
     * @param ridgeDeg     the compass way the ridge runs (0–180); NaN for a flat roof
     */
    public record Roof(String shape, double pitchDeg, double footprintM2, double ridgeDeg, List<Plane> planes,
                       double[] frame) {
        public double totalM2() {
            return planes.stream().mapToDouble(Plane::areaM2).sum();
        }
    }

    /** Something standing on the roof: its kind ("chimney", "skylight", "dormer", "other") and where (m east, north). */
    public record Thing(String kind, double x, double y) {
    }

    private RoofPlanes() {
    }

    /** The outline [lon, lat] as metres east and north of its corners' middle (as the app places what is on the roof). */
    public static List<double[]> metres(List<double[]> lonLat) {
        List<double[]> ring = new ArrayList<>(lonLat);
        if (ring.size() > 1 && ring.get(0)[0] == ring.get(ring.size() - 1)[0] && ring.get(0)[1] == ring.get(ring.size() - 1)[1]) {
            ring.remove(ring.size() - 1);
        }
        double lon0 = 0, lat0 = 0;
        for (double[] p : ring) {
            lon0 += p[0];
            lat0 += p[1];
        }
        lon0 /= ring.size();
        lat0 /= ring.size();
        double k = Math.cos(Math.toRadians(lat0));
        List<double[]> out = new ArrayList<>();
        for (double[] p : ring) out.add(new double[]{(p[0] - lon0) * M_PER_DEG * k, (p[1] - lat0) * M_PER_DEG});
        return out;
    }

    /** The roof over an outline (metres east, north), with what stands on it. */
    public static Roof of(List<double[]> ring, String shape, double pitchDeg, List<Thing> things) {
        double plan = Math.abs(area(ring));
        String s = shape == null ? "gable" : shape;
        if (ring.size() < 3 || !(plan > 0)) return new Roof(s, pitchDeg, 0, Double.NaN, List.of(), null);
        if (s.equals("flat")) {
            double[] r = smallestRectangle(ring);
            double left = plan * edgeShare(r[1], r[2]);
            for (Thing t : things) left -= room(t.kind());
            return new Roof(s, 0, plan, Double.NaN, List.of(new Plane(Math.max(0, left), Double.NaN, things.size())), null);
        }
        // The ridge: along the longer side of the smallest rectangle round the outline.
        double[] rect = smallestRectangle(ring);
        double angle = rect[0], lengthM = rect[1], widthM = rect[2];
        double ux = Math.cos(angle), uy = Math.sin(angle); // along the ridge
        double vx = -uy, vy = ux; // across it
        boolean gambrel = s.equals("gambrel"), dutch = s.equals("dutchGable");
        if (gambrel) pitchDeg = GAMBREL_UPPER_DEG;
        double slope = 1 / Math.cos(Math.toRadians(pitchDeg));
        double half = widthM / 2, upper = half * (1 - GAMBREL_LOWER_SHARE);
        double endDepth = dutch ? DUTCH_HIP_SHARE * half : half;
        double across1 = azimuth(vx, vy), across2 = azimuth(-vx, -vy);
        double along1 = azimuth(ux, uy), along2 = azimuth(-ux, -uy);
        double ridge = azimuth(ux, uy) % 180;

        List<double[]> parts = new ArrayList<>(); // plan m², azimuth
        if (gambrel) {
            // The panels' planes: the upper slopes only (the steep lower ones are nearly walls).
            parts.add(new double[]{plan / 2 * (upper / half), across1});
            parts.add(new double[]{plan / 2 * (upper / half), across2});
        } else if ((s.equals("hip") || dutch) && lengthM > 0 && widthM > 0) {
            double scale = plan / (lengthM * widthM);
            // A hipped end is a triangle (W²/4); a Dutch gable's stops part of the way up: a trapezoid.
            double end = endDepth * (widthM - endDepth) * scale;
            double side = (plan - 2 * end) / 2;
            parts.add(new double[]{side, across1});
            parts.add(new double[]{side, across2});
            parts.add(new double[]{end, along1});
            parts.add(new double[]{end, along2});
        } else {
            parts.add(new double[]{plan / 2, across1});
            parts.add(new double[]{plan / 2, across2});
        }
        double[] left = new double[parts.size()];
        int[] count = new int[parts.size()];
        // A plane runs the length of the roof and from the eaves to the ridge (half the width, on the slope).
        double edge = edgeShare(lengthM, (gambrel ? upper : half) * slope);
        for (int i = 0; i < parts.size(); i++) left[i] = parts.get(i)[0] * slope * edge;
        for (Thing t : things) {
            // Which plane it stands on: across the ridge by its side, at an end of a hip roof
            // where the end is nearer than the side.
            double along = t.x() * ux + t.y() * uy, acrossM = t.x() * vx + t.y() * vy;
            int i = acrossM >= 0 ? 0 : 1;
            double toEnd = lengthM / 2 - Math.abs(along);
            if (parts.size() == 4 && toEnd < widthM / 2 - Math.abs(acrossM) && toEnd < endDepth) i = along >= 0 ? 2 : 3;
            // Low on a gambrel's steep slope: it takes nothing from the panels' room.
            if (gambrel && Math.abs(acrossM) > upper) continue;
            left[i] -= room(t.kind());
            count[i]++;
        }
        List<Plane> planes = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) planes.add(new Plane(Math.max(0, left[i]), parts.get(i)[1], count[i]));
        return new Roof(s, pitchDeg, plan, ridge, planes, new double[] {ux, uy, lengthM, widthM});
    }

    /** Which plane of [roof] the point (m east, north) is on: as for what stands on the roof. */
    public static int planeAt(Roof roof, double x, double y) {
        if (roof.frame() == null) return 0;
        double ux = roof.frame()[0], uy = roof.frame()[1], lengthM = roof.frame()[2], widthM = roof.frame()[3];
        double along = x * ux + y * uy, acrossM = -x * uy + y * ux;
        int i = acrossM >= 0 ? 0 : 1;
        double toEnd = lengthM / 2 - Math.abs(along);
        double endDepth = roof.shape().equals("dutchGable") ? DUTCH_HIP_SHARE * widthM / 2 : widthM / 2;
        if (roof.planes().size() == 4 && toEnd < widthM / 2 - Math.abs(acrossM) && toEnd < endDepth) i = along >= 0 ? 2 : 3;
        // A gambrel's panels are on its upper slopes: a point on a steep lower one is on none of them.
        if (roof.shape().equals("gambrel") && Math.abs(acrossM) > widthM / 2 * (1 - GAMBREL_LOWER_SHARE)) return -1;
        return i;
    }

    /**
     * Points on the planes [which] of the roof, about every metre (at most about [most]): where they
     * are (m east, north, up, the eaves at [eavesM]) and which way the panels there face. On a flat
     * roof the panels are taken tilted {@link #FLAT_ROOF_TILT_DEG} towards the equator.
     */
    public static List<Shading.Spot> spots(List<double[]> ring, Roof roof, java.util.Set<Integer> which, double eavesM,
                                           double latDeg, int most) {
        double x0 = Double.POSITIVE_INFINITY, x1 = Double.NEGATIVE_INFINITY, y0 = x0, y1 = x1;
        for (double[] p : ring) {
            x0 = Math.min(x0, p[0]);
            x1 = Math.max(x1, p[0]);
            y0 = Math.min(y0, p[1]);
            y1 = Math.max(y1, p[1]);
        }
        double step = Math.max(1, Math.sqrt((x1 - x0) * (y1 - y0) / Math.max(1, most)));
        double tan = Math.tan(Math.toRadians(roof.pitchDeg()));
        List<Shading.Spot> out = new ArrayList<>();
        for (double x = x0 + step / 2; x < x1; x += step) {
            for (double y = y0 + step / 2; y < y1; y += step) {
                if (!Shading.inside(ring, x, y)) continue;
                int i = planeAt(roof, x, y);
                if (!which.contains(i) || i >= roof.planes().size()) continue;
                Plane p = roof.planes().get(i);
                double z = eavesM + 0.3;
                double nx, ny, nz;
                if (p.flat()) {
                    double t = Math.toRadians(FLAT_ROOF_TILT_DEG), az = Math.toRadians(latDeg < 0 ? 0 : 180);
                    nx = Math.sin(t) * Math.sin(az);
                    ny = Math.sin(t) * Math.cos(az);
                    nz = Math.cos(t);
                } else {
                    double[] f = roof.frame();
                    double along = x * f[0] + y * f[1], acrossM = -x * f[1] + y * f[0];
                    double toEdge = f[3] / 2 - Math.abs(acrossM);
                    double toEnd = f[2] / 2 - Math.abs(along);
                    if (roof.planes().size() == 4 && (!roof.shape().equals("dutchGable") || toEnd < DUTCH_HIP_SHARE * f[3] / 2)) {
                        toEdge = Math.min(toEdge, toEnd);
                    }
                    if (roof.shape().equals("gambrel")) {
                        // Up the steep lower slope to the break, then the upper one.
                        double low = GAMBREL_LOWER_SHARE * f[3] / 2;
                        z = eavesM + low * Math.tan(Math.toRadians(GAMBREL_LOWER_DEG))
                                + Math.max(0, toEdge - low) * tan + 0.1;
                    } else {
                        z = eavesM + Math.max(0, toEdge) * tan + 0.1;
                    }
                    double t = Math.toRadians(roof.pitchDeg()), az = Math.toRadians(p.azimuthDeg());
                    nx = Math.sin(t) * Math.sin(az);
                    ny = Math.sin(t) * Math.cos(az);
                    nz = Math.cos(t);
                }
                out.add(new Shading.Spot(x, y, z, nx, ny, nz));
            }
        }
        return out;
    }

    /**
     * Panels on a flat roof stand tilted this much towards the equator [engineer, 2026-12-03: about 25° facing south,
     * 5–10° for east–west pairs; decided with Gál Timea: facing the equator].
     */
    public static final double FLAT_ROOF_TILT_DEG = 25;

    /** Kept free along the edges of a roof plane, m [engineer, 2026-12-03, from the expert's answers]. */
    public static final double EDGE_M = 0.5;

    /** The share of a plane [lengthM] × [depthM] left after {@link #EDGE_M} along each edge. */
    public static double edgeShare(double lengthM, double depthM) {
        if (!(lengthM > 0) || !(depthM > 0)) return 1;
        return Math.max(0, lengthM - 2 * EDGE_M) * Math.max(0, depthM - 2 * EDGE_M) / (lengthM * depthM);
    }

    /** The room a thing on the roof takes, with the room kept round it, m² (the app's sizes). */
    public static double room(String kind) {
        double w, d;
        switch (kind == null ? "" : kind) {
            case "chimney" -> {
                return KeptFree.CHIMNEY_M2.typical();
            }
            case "skylight" -> {
                w = 1.0;
                d = 0.8;
            }
            case "dormer" -> {
                w = 1.5;
                d = 1.5;
            }
            default -> {
                w = 0.8;
                d = 0.5;
            }
        }
        return (w + 2 * KeptFree.MARGIN_M) * (d + 2 * KeptFree.MARGIN_M);
    }

    /**
     * The compass way side [wall] of an outline (metres east, north) faces outwards, as the app
     * numbers the sides: the outline counter-clockwise, side i from corner i to corner i + 1.
     * NaN when there is no such side.
     */
    public static double wallAzimuth(List<double[]> ring, int wall) {
        List<double[]> r = new ArrayList<>(ring);
        if (area(r) < 0) java.util.Collections.reverse(r);
        if (wall < 0 || wall >= r.size()) return Double.NaN;
        double[] a = r.get(wall), b = r.get((wall + 1) % r.size());
        double dx = b[0] - a[0], dy = b[1] - a[1];
        if (Math.hypot(dx, dy) < 1e-9) return Double.NaN;
        return azimuth(dy, -dx);
    }

    /** Eight points of the compass, for the report: "south", "southWest" … */
    public static String compassName(double azimuthDeg) {
        String[] names = {"north", "northEast", "east", "southEast", "south", "southWest", "west", "northWest"};
        return names[(int) Math.round(((azimuthDeg % 360) + 360) % 360 / 45) % 8];
    }

    /** The way a plane faces, for the solar sums: within 22.5° of a point of the compass rose. */
    public static SolarPv.Facing facing(Plane p) {
        if (p.flat()) return SolarPv.Facing.FLAT;
        double fromSouth = Math.abs(((p.azimuthDeg() - 180) % 360 + 540) % 360 - 180);
        if (fromSouth <= 22.5) return SolarPv.Facing.SOUTH;
        if (fromSouth <= 67.5) return SolarPv.Facing.SOUTH_EAST_OR_WEST;
        if (fromSouth <= 112.5) return SolarPv.Facing.EAST_OR_WEST;
        if (fromSouth <= 157.5) return SolarPv.Facing.NORTH_EAST_OR_WEST;
        return SolarPv.Facing.NORTH;
    }

    /** Compass degrees of a direction (x east, y north): 0 north, 90 east. */
    static double azimuth(double x, double y) {
        return (Math.toDegrees(Math.atan2(x, y)) + 360) % 360;
    }

    /** Signed area of a ring, m². */
    static double area(List<double[]> ring) {
        double s = 0;
        for (int i = 0; i < ring.size(); i++) {
            double[] a = ring.get(i), b = ring.get((i + 1) % ring.size());
            s += a[0] * b[1] - b[0] * a[1];
        }
        return s / 2;
    }

    /** The smallest rectangle round the points: {angle of its longer side (radians), its length, its width}. */
    static double[] smallestRectangle(List<double[]> pts) {
        double best = Double.POSITIVE_INFINITY;
        double[] out = {0, 0, 0};
        for (int i = 0; i < pts.size(); i++) {
            double[] a = pts.get(i), b = pts.get((i + 1) % pts.size());
            double ex = b[0] - a[0], ey = b[1] - a[1];
            double len = Math.hypot(ex, ey);
            if (len < 1e-9) continue;
            double ux = ex / len, uy = ey / len;
            double u0 = Double.POSITIVE_INFINITY, u1 = Double.NEGATIVE_INFINITY, v0 = u0, v1 = u1;
            for (double[] p : pts) {
                double u = p[0] * ux + p[1] * uy, v = -p[0] * uy + p[1] * ux;
                u0 = Math.min(u0, u);
                u1 = Math.max(u1, u);
                v0 = Math.min(v0, v);
                v1 = Math.max(v1, v);
            }
            double l = u1 - u0, w = v1 - v0;
            if (l * w < best - 1e-9) {
                best = l * w;
                double ang = Math.atan2(uy, ux);
                out = l >= w ? new double[]{ang, l, w} : new double[]{ang + Math.PI / 2, w, l};
            }
        }
        return out;
    }
}
