package com.weshape.backend.calc;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a small wind turbine could stand on the plot the person drew (Gál Timea, 2026-12-03). A turbine
 * must stand back from every side of the plot ({@link Wind#setbackM}); a plot's size alone does not say
 * that it fits (a long, narrow plot of 4,000 m² may have no such spot), so the plot itself is looked at.
 *
 * <p>Spots on a grid over the plot are tried: inside the plot, on free ground (only the parts drawn as
 * free when the person said only part of the garden is free), not on the house. For each, its distance to
 * the nearest side of the plot; the farthest one is the answer. The grid step is a 400th of the plot's
 * longer side, at least 0.25 m, so the answer is off by at most about one step.
 */
public final class TurbineSpot {

    /** Grid steps along the plot's longer side. */
    static final int STEPS = 400;
    static final double MIN_STEP_M = 0.25;

    private TurbineSpot() {
    }

    /**
     * The largest distance to the plot's sides of any free spot on it, m (0 when there is none).
     *
     * @param plot      the plot's corners, [latitude, longitude]
     * @param freeParts the free parts drawn on it ([latitude, longitude] corners each), or null when all of
     *                  it is free
     * @param house     the house's corners, [latitude, longitude], or null / empty without one
     */
    public static double farthestFromSides(List<double[]> plot, List<List<double[]>> freeParts, List<double[]> house) {
        return farthestFromSides(plot, freeParts, house, null);
    }

    /** A further test of a spot, at [latitude, longitude]. */
    public interface Check {
        boolean ok(double lat, double lon);
    }

    /**
     * As {@link #farthestFromSides(List, List, List)}, counting only the spots that also pass [check] (null: all of
     * them). The check is asked only for spots farther from the sides than the best one so far.
     */
    public static double farthestFromSides(List<double[]> plot, List<List<double[]>> freeParts, List<double[]> house,
                                           Check check) {
        if (plot == null || plot.size() < 3) return 0;
        double lat0 = 0, lon0 = 0;
        for (double[] p : plot) {
            lat0 += p[0];
            lon0 += p[1];
        }
        lat0 /= plot.size();
        lon0 /= plot.size();
        double k = Math.cos(Math.toRadians(lat0));
        List<double[]> ring = metres(plot, lat0, lon0, k);
        List<List<double[]>> parts = null;
        if (freeParts != null) {
            parts = new ArrayList<>();
            for (List<double[]> part : freeParts) {
                if (part != null && part.size() >= 3) parts.add(metres(part, lat0, lon0, k));
            }
            if (parts.isEmpty()) return 0;
        }
        List<double[]> home = house == null || house.size() < 3 ? null : metres(house, lat0, lon0, k);

        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] p : ring) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        double step = Math.max(MIN_STEP_M, Math.max(maxX - minX, maxY - minY) / STEPS);
        double best = 0;
        for (double y = minY + step / 2; y < maxY; y += step) {
            for (double x = minX + step / 2; x < maxX; x += step) {
                if (!inside(ring, x, y)) continue;
                if (home != null && inside(home, x, y)) continue;
                if (parts != null && !insideAny(parts, x, y)) continue;
                double d = toSides(ring, x, y);
                if (d <= best) continue;
                if (check != null && !check.ok(lat0 + y / RoofPlanes.M_PER_DEG, lon0 + x / (RoofPlanes.M_PER_DEG * k))) continue;
                best = d;
            }
        }
        return best;
    }

    /** Corners [lat, lon] as metres east and north of (lat0, lon0). */
    private static List<double[]> metres(List<double[]> latLon, double lat0, double lon0, double k) {
        List<double[]> out = new ArrayList<>();
        for (double[] p : latLon) {
            out.add(new double[]{(p[1] - lon0) * RoofPlanes.M_PER_DEG * k, (p[0] - lat0) * RoofPlanes.M_PER_DEG});
        }
        return out;
    }

    private static boolean insideAny(List<List<double[]>> rings, double x, double y) {
        for (List<double[]> ring : rings) {
            if (inside(ring, x, y)) return true;
        }
        return false;
    }

    /** Whether (x, y) is inside the ring (even-odd rule). */
    public static boolean inside(List<double[]> ring, double x, double y) {
        boolean in = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double[] a = ring.get(i);
            double[] b = ring.get(j);
            if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
        }
        return in;
    }

    /** Distance from (x, y) to the nearest side of the ring, m. */
    public static double toSides(List<double[]> ring, double x, double y) {
        double best = Double.MAX_VALUE;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double[] a = ring.get(j);
            double[] b = ring.get(i);
            double dx = b[0] - a[0], dy = b[1] - a[1];
            double len2 = dx * dx + dy * dy;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / len2));
            best = Math.min(best, Math.hypot(x - a[0] - t * dx, y - a[1] - t * dy));
        }
        return best;
    }
}
