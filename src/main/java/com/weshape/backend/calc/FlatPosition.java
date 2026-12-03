package com.weshape.backend.calc;

/**
 * How much of a detached house's heat loss a flat in a block has, by where it is in the block
 * (Gál Timea, 2026-11-30, from the flat drawn in the app's 3D step). The heating classes of
 * {@link HeatDemand} are measured on single-family houses [S2], which lose heat through all
 * their walls, the roof and the floor; a flat loses it only where it meets the outside.
 *
 * <p>A house's heat loss split by where it goes [Judgement, WeShape, to be confirmed by an
 * expert]: windows {@link HeatDemand#WINDOW_SHARE} of the fabric loss [S6], fresh air about a
 * fifth of all, the rest walls, roof and floor in the usual proportions of a detached house.
 * The flat keeps:
 * <ul>
 *   <li>fresh air: all of it (it is aired like any home);</li>
 *   <li>walls: the length of its outside walls against a detached house's four (2 × (A + B));
 *       a corner flat has two outside walls;</li>
 *   <li>windows: its own window area against a house's usual {@link #HOUSE_WINDOW_SHARE} of the
 *       floor, at most twice that;</li>
 *   <li>roof: only on the top floor; floor: only on the ground floor (over a cellar or the
 *       ground).</li>
 * </ul>
 * A flat between heated flats on every side then comes out at roughly 40–50% of a house of the
 * same size and age, a corner flat or one under the roof higher; never less than
 * {@link #MIN_FACTOR} (stairwells and neighbours are not always heated).
 */
public final class FlatPosition {

    /** Fresh air (ventilation and leaks): about a fifth of a house's heat loss [Judgement]. */
    public static final double AIR = 0.20;
    /** Windows: the expert's share of the rest [S6]. */
    public static final double WINDOWS = (1 - AIR) * HeatDemand.WINDOW_SHARE;
    /** Walls, roof and floor of the rest, in a detached house's usual proportions [Judgement]. */
    public static final double WALLS = (1 - AIR - WINDOWS) * 0.55;
    public static final double ROOF = (1 - AIR - WINDOWS) * 0.27;
    public static final double FLOOR = (1 - AIR - WINDOWS) * 0.18;
    /** Window area of a house, as a share of its floor area [Judgement: usually 12–20%]. */
    public static final double HOUSE_WINDOW_SHARE = 0.15;
    /** Never less than this share of a house's (unheated stairwells, a neighbour away) [Judgement]. */
    public static final double MIN_FACTOR = 0.35;

    private FlatPosition() {
    }

    /**
     * @param lengthM    the flat along its outside wall (A)
     * @param depthM     how deep it goes into the block (B)
     * @param corner     on a corner of the block: two outside walls
     * @param topFloor   under the roof
     * @param groundFloor over a cellar or the ground
     * @param windowsM2  its windows, m² (NaN when none were drawn: a house's usual share)
     * @return the share of a detached house's heating that the flat needs, same size and age
     */
    public static double factor(double lengthM, double depthM, boolean corner, boolean topFloor, boolean groundFloor,
                                double windowsM2) {
        if (!(lengthM > 0) || !(depthM > 0)) return 1;
        double outsideWall = corner ? lengthM + depthM : lengthM;
        double walls = WALLS * Math.min(1, outsideWall / (2 * (lengthM + depthM)));
        double windowShare = Double.isNaN(windowsM2) ? HOUSE_WINDOW_SHARE : windowsM2 / (lengthM * depthM);
        double windows = WINDOWS * Math.min(2, windowShare / HOUSE_WINDOW_SHARE);
        double f = AIR + walls + windows + (topFloor ? ROOF : 0) + (groundFloor ? FLOOR : 0);
        return Math.max(MIN_FACTOR, Math.min(1, f));
    }
}
