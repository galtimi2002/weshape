package com.weshape.backend.calc;

import java.util.ArrayList;
import java.util.List;

/**
 * Shade on the panels from the buildings and trees around (Gál Timea, 2026-11-30): the sun's path at
 * the place, every hour of every day of a year, and for points on the panels' surface whether a
 * building or a tree stands between them and the sun.
 *
 * <ul>
 *   <li>Buildings (and what the person marked) are upright blocks of their outline and height;
 *       trees a crown of radius {@link #crownM} from {@link #CROWN_FROM} of their height to the top,
 *       holding back {@link #TREE_SHADE} of the direct light the whole year (the engineer, 2026-12-03: about
 *       85% in leaf, 35–40% bare; decided with Gál Timea: in leaf all year, as the map does not say whether a
 *       tree loses its leaves). Light through two crowns: 1 − 0.15²; a building behind a tree: all.</li>
 *   <li>Each hour counts by the direct sunlight a clear sky gives then ({@link SunPath#clearBeam})
 *       times how squarely it falls on the panel; shade takes that hour's direct light away from
 *       the points it falls on.</li>
 *   <li>Shade takes only direct light: the diffuse light of the sky stays (a little is lost too,
 *       not counted). The share of the month's light that is diffuse comes from PVGIS (Kd, diffuse
 *       to global on a level surface); without it {@link #DIFFUSE_FALLBACK}.</li>
 *   <li>The production lost in a month = the direct share of the light on the panels (from the level
 *       ground's by Rb, the direct light on the panel against on the ground, and the sky the panel
 *       faces) × the share of its direct light shaded;
 *       the year's = the months' weighed by the production of each month.</li>
 * </ul>
 * The ground around the land shown in the app is taken as flat (PVGIS counts the far horizon).
 * The engineer's answers (2026-12-03, docs/drawing-calculations.md section 5): crown radius 0.3 × height from
 * 0.25 × height, no upper limit; diffuse fallback 0.45 (temperate); no factor for the diffuse light a tall block
 * hides, but a warning when over {@link #WARN_SHADED} of the panels' direct light is shaded.
 */
public final class Shading {

    /** Where a tree's crown starts, as a share of its height [engineer, 2026-12-03]. */
    public static final double CROWN_FROM = 0.25;
    /** A crown's radius as a share of the tree's height [engineer, 2026-12-03]; at least {@link #CROWN_MIN_M}. */
    public static final double CROWN_RADIUS = 0.3;
    public static final double CROWN_MIN_M = 1.5;
    /** The share of the direct light a tree in leaf holds back [engineer, 2026-12-03: about 85%]. */
    public static final double TREE_SHADE = 0.85;
    /**
     * Without PVGIS: the diffuse share of the light [engineer, 2026-12-03: 0.45–0.5 in a temperate climate,
     * 0.2–0.3 in a dry one; the temperate figure, as the app cannot tell a dry climate yet].
     */
    public static final double DIFFUSE_FALLBACK = 0.45;
    /** Over this share of the panels' direct light shaded the report warns (string losses) [engineer, 2026-12-03]. */
    public static final double WARN_SHADED = 0.40;
    /** Farther than this a building or tree is not looked at, m. */
    public static final double FAR_M = 250;

    /** A tree's crown radius, m: 0.3 × its height, at least 1.5 m [engineer, 2026-12-03: no upper limit]. */
    public static double crownM(double heightM) {
        return Math.max(CROWN_MIN_M, heightM * CROWN_RADIUS);
    }

    /**
     * Something that can shade: an upright block ([ring] of corners, metres east and north, from
     * the ground to [top]), or a tree ([ring] null; a crown round [cx], [cy] of radius [radius]
     * from [bottom] to [top]).
     */
    public record Obstacle(String name, List<double[]> ring, double cx, double cy, double radius, double bottom, double top) {
        public static Obstacle block(String name, List<double[]> ring, double heightM) {
            double cx = 0, cy = 0;
            for (double[] p : ring) {
                cx += p[0];
                cy += p[1];
            }
            return new Obstacle(name, ring, cx / ring.size(), cy / ring.size(), 0, 0, heightM);
        }

        public static Obstacle tree(String name, double x, double y, double heightM) {
            return new Obstacle(name, null, x, y, crownM(heightM), CROWN_FROM * heightM, heightM);
        }
    }

    /** A point on the panels: where it is (m east, north, up) and which way the panel faces (a unit vector). */
    public record Spot(double x, double y, double z, double nx, double ny, double nz) {
    }

    /**
     * @param yearLoss      the share of the year's production lost to shade
     * @param monthLoss     the same each month, January first
     * @param directShaded  the share of each month's direct light shaded
     * @param hoursPerDay   hours a day, on average each month, the middle of the panels is in shade while the sun is on them
     * @param main          what shades most (null when nothing does)
     * @param mainShare     its share of all the direct light shaded
     * @param yearShaded    the share of the year's direct light on the panels that is shaded
     */
    public record Result(double yearLoss, double[] monthLoss, double[] directShaded, double[] hoursPerDay, Obstacle main,
                         double mainShare, double yearShaded) {

        /** Over {@link #WARN_SHADED} shaded: a partly shaded string loses more than the light (engineer). */
        public boolean warn() {
            return yearShaded > WARN_SHADED;
        }
    }

    private Shading() {
    }

    /**
     * @param diffuse           the diffuse share of the light each month (PVGIS Kd); null: {@link #DIFFUSE_FALLBACK}
     * @param monthlyProduction the production each month, to weigh the months; null: by the light they give
     */
    public static Result of(List<Spot> spots, List<Obstacle> obstacles, double latDeg, double[] diffuse,
                            double[] monthlyProduction) {
        List<Obstacle> near = new ArrayList<>();
        Spot middle = spots.isEmpty() ? null : spots.get(spots.size() / 2);
        for (Obstacle o : obstacles) {
            if (middle == null || Math.hypot(o.cx() - middle.x(), o.cy() - middle.y()) <= FAR_M) near.add(o);
        }
        double[] total = new double[12], shaded = new double[12], hours = new double[12], level = new double[12];
        double[] byObstacle = new double[near.size()];
        for (int day = 1; day <= 365; day++) {
            int m = SunPath.month(day);
            for (int hour = 0; hour < 24; hour++) {
                double[] sun = SunPath.position(latDeg, day, hour + 0.5);
                if (sun[0] <= 0) continue;
                double beam = SunPath.clearBeam(sun[0]);
                double el = Math.toRadians(sun[0]), az = Math.toRadians(sun[1]);
                double sx = Math.cos(el) * Math.sin(az), sy = Math.cos(el) * Math.cos(az), sz = Math.sin(el);
                boolean middleShaded = false;
                for (Spot s : spots) {
                    level[m] += beam * sz;
                    double cos = s.nx() * sx + s.ny() * sy + s.nz() * sz;
                    if (cos <= 0) continue;
                    double w = beam * cos;
                    total[m] += w;
                    double[] cut = blocked(s, sx, sy, sz, near);
                    int hit = (int) cut[1];
                    if (hit >= 0) {
                        shaded[m] += w * cut[0];
                        byObstacle[hit] += w * cut[0];
                        if (s == middle) middleShaded = true;
                    }
                }
                if (middleShaded) hours[m]++;
            }
        }
        double[] monthLoss = new double[12], directShaded = new double[12], hoursPerDay = new double[12];
        // How much of the sky the panels face: (1 + cos tilt) ÷ 2 (isotropic sky), over the spots.
        double skyView = 0;
        for (Spot s : spots) skyView += (1 + s.nz()) / 2;
        skyView = spots.isEmpty() ? 1 : skyView / spots.size();
        double lost = 0, all = 0;
        for (int m = 0; m < 12; m++) {
            directShaded[m] = total[m] > 0 ? shaded[m] / total[m] : 0;
            double kd = diffuse != null && diffuse.length == 12 && diffuse[m] >= 0 && diffuse[m] <= 1 ? diffuse[m] : DIFFUSE_FALLBACK;
            // The direct share of the light on the panels, not on level ground: a panel turned to the low
            // winter sun gets more of it direct (Rb, the direct light on the panel against on the ground,
            // from the same clear-sky hours) and less of the sky (found against PVGIS, 2026-11-30).
            double rb = level[m] > 0 ? total[m] / level[m] : 1;
            double direct = (1 - kd) * rb, sky = kd * skyView;
            double directShare = direct + sky > 0 ? direct / (direct + sky) : 0;
            monthLoss[m] = directShare * directShaded[m];
            double weight = monthlyProduction != null && monthlyProduction.length == 12 ? monthlyProduction[m] : total[m];
            lost += weight * monthLoss[m];
            all += weight;
            hoursPerDay[m] = hours[m] / SunPath.MONTH_DAYS[m];
        }
        int main = -1;
        double sum = 0;
        for (int i = 0; i < byObstacle.length; i++) {
            sum += byObstacle[i];
            if (byObstacle[i] > 0 && (main < 0 || byObstacle[i] > byObstacle[main])) main = i;
        }
        double totalAll = 0, shadedAll = 0;
        for (int m = 0; m < 12; m++) {
            totalAll += total[m];
            shadedAll += shaded[m];
        }
        return new Result(all > 0 ? lost / all : 0, monthLoss, directShaded, hoursPerDay, main < 0 ? null : near.get(main),
                main < 0 ? 0 : byObstacle[main] / sum, totalAll > 0 ? shadedAll / totalAll : 0);
    }

    /**
     * The horizon seen from [s]: in [directions] equal steps from north clockwise, how high (degrees)
     * the buildings and trees around reach above the spot, 0 where nothing does. In the form PVGIS takes
     * as a horizon of its own ("userhorizon"), to check this shade against PVGIS's.
     */
    public static double[] horizon(Spot s, List<Obstacle> obstacles, int directions) {
        double[] out = new double[directions];
        for (int k = 0; k < directions; k++) {
            double az = Math.toRadians(360.0 * k / directions);
            double dx = Math.sin(az), dy = Math.cos(az);
            double best = 0;
            for (Obstacle o : obstacles) {
                double u = o.ring() == null ? treeHit(s, dx, dy, 0, new Obstacle(o.name(), null, o.cx(), o.cy(), o.radius(),
                        Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY))
                        : blockHit(s, dx, dy, 0, new Obstacle(o.name(), o.ring(), o.cx(), o.cy(), 0, 0, Double.POSITIVE_INFINITY));
                if (Double.isInfinite(u) || u > FAR_M) continue;
                double angle = Math.toDegrees(Math.atan2(o.top() - s.z(), Math.max(u, 0.1)));
                best = Math.max(best, angle);
            }
            out[k] = best;
        }
        return out;
    }

    /**
     * How much of the sun's direct light is held back on its way to the spot, and the nearest obstacle in the way
     * (−1 when nothing is): a building holds back all of it, each tree crown {@link #TREE_SHADE}.
     */
    static double[] blocked(Spot s, double sx, double sy, double sz, List<Obstacle> obstacles) {
        double flat = Math.hypot(sx, sy);
        if (flat < 1e-9) return new double[] {0, -1};
        double dx = sx / flat, dy = sy / flat, rise = sz / flat;
        int best = -1;
        double bestU = Double.POSITIVE_INFINITY, through = 1;
        boolean building = false;
        for (int i = 0; i < obstacles.size(); i++) {
            Obstacle o = obstacles.get(i);
            double u = o.ring() == null ? treeHit(s, dx, dy, rise, o) : blockHit(s, dx, dy, rise, o);
            if (Double.isInfinite(u)) continue;
            if (o.ring() == null) through *= 1 - TREE_SHADE;
            else building = true;
            if (u < bestU) {
                bestU = u;
                best = i;
            }
        }
        return new double[] {best < 0 ? 0 : building ? 1 : 1 - through, best};
    }

    /** The nearest obstacle between the spot and the sun, or −1. */
    static int firstHit(Spot s, double sx, double sy, double sz, List<Obstacle> obstacles) {
        double flat = Math.hypot(sx, sy);
        if (flat < 1e-9) return -1; // the sun straight overhead: nothing beside the spot shades it
        double dx = sx / flat, dy = sy / flat, rise = sz / flat; // per metre along the ground
        int best = -1;
        double bestU = Double.POSITIVE_INFINITY;
        for (int i = 0; i < obstacles.size(); i++) {
            Obstacle o = obstacles.get(i);
            double u = o.ring() == null ? treeHit(s, dx, dy, rise, o) : blockHit(s, dx, dy, rise, o);
            if (u < bestU) {
                bestU = u;
                best = i;
            }
        }
        return best;
    }

    /** Where (m along the ground) the ray from the spot enters a block below its top; +∞ if it passes. */
    static double blockHit(Spot s, double dx, double dy, double rise, Obstacle o) {
        List<double[]> r = o.ring();
        List<Double> cuts = new ArrayList<>();
        for (int i = 0; i < r.size(); i++) {
            double[] a = r.get(i), b = r.get((i + 1) % r.size());
            double ex = b[0] - a[0], ey = b[1] - a[1];
            double den = dx * ey - dy * ex;
            if (Math.abs(den) < 1e-12) continue;
            double ax = a[0] - s.x(), ay = a[1] - s.y();
            double u = (ax * ey - ay * ex) / den; // along the ray
            double t = (ax * dy - ay * dx) / den; // along the side
            if (u > 1e-6 && t >= 0 && t < 1) cuts.add(u);
        }
        if (cuts.isEmpty()) return Double.POSITIVE_INFINITY;
        cuts.sort(Double::compare);
        // Outside to start with: the ray is inside between the 1st and 2nd cut, the 3rd and 4th …
        boolean inside = inside(r, s.x(), s.y());
        double enter = inside ? 0 : cuts.get(0);
        for (int k = inside ? 0 : 1; ; k += 2) {
            if (s.z() + enter * rise < o.top()) return enter;
            if (k + 1 >= cuts.size()) return Double.POSITIVE_INFINITY;
            enter = cuts.get(k + 1);
        }
    }

    /** Where (m along the ground) the ray from the spot enters a tree's crown; +∞ if it passes. */
    static double treeHit(Spot s, double dx, double dy, double rise, Obstacle o) {
        double fx = s.x() - o.cx(), fy = s.y() - o.cy();
        double b = fx * dx + fy * dy, c = fx * fx + fy * fy - o.radius() * o.radius();
        double disc = b * b - c;
        if (disc < 0) return Double.POSITIVE_INFINITY;
        double root = Math.sqrt(disc);
        double u0 = -b - root, u1 = -b + root;
        if (u1 <= 1e-6) return Double.POSITIVE_INFINITY;
        u0 = Math.max(u0, 0);
        double z0 = s.z() + u0 * rise, z1 = s.z() + u1 * rise;
        return z0 < o.top() && z1 > o.bottom() ? u0 : Double.POSITIVE_INFINITY;
    }

    static boolean inside(List<double[]> r, double x, double y) {
        boolean in = false;
        for (int i = 0, j = r.size() - 1; i < r.size(); j = i++) {
            double[] a = r.get(i), b = r.get(j);
            if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
        }
        return in;
    }
}
