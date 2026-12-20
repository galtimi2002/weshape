package com.weshape.backend.calc;

/**
 * How much of a detached house's heat loss a flat in a block has, by where it is in the block
 * (Gál Timea, 2026-11-30, from the flat drawn in the app's 3D step). The heating classes of
 * {@link HeatDemand} are measured on single-family houses [S2], which lose heat through all
 * their walls, the roof and the floor; a flat loses it only where it meets the outside.
 *
 * <p>The heat loss split by where it goes: the block of flats row the engineer gave (2026-12-03, TABULA, the
 * German 3-storey example; docs/drawing-calculations.md section 5): fresh air 22%, windows 24%, walls 40%,
 * roof 7%, floor 7%. Decided with Gál Timea: a flat is always in a block, so the block's split (before: our
 * estimate 20 / 26 / 29.7 / 14.6 / 9.7%, which the engineer found fine for blocks).
 * The flat keeps:
 * <ul>
 *   <li>fresh air: all of it (it is aired like any home);</li>
 *   <li>walls: the length of its outside walls against a detached house's four (2 × (A + B));
 *       a corner flat has two outside walls;</li>
 *   <li>windows: its own window area against a house's usual {@link #HOUSE_WINDOW_SHARE} of the
 *       floor, at most twice that; the floor is the flat's real area when given (KAN-346: a flat that is not a
 *       rectangle has less floor than A × B);</li>
 *   <li>roof: only on the top floor; floor: only on the ground floor (over a cellar or the
 *       ground).</li>
 * </ul>
 * A flat between heated flats on every side then comes out at roughly 45% of a house of the
 * same size and age, a corner flat or one under the roof higher; never less than
 * {@link #MIN_FACTOR} (stairwells and neighbours are not always heated).
 */
public final class FlatPosition {

    /** Fresh air (ventilation and leaks) [engineer, 2026-12-03: block of flats, TABULA]. */
    public static final double AIR = 0.22;
    /** Windows [engineer, 2026-12-03: block of flats, TABULA]. */
    public static final double WINDOWS = 0.24;
    /** Walls (with the thermal bridges), roof and floor [engineer, 2026-12-03: block of flats, TABULA]. */
    public static final double WALLS = 0.40;
    public static final double ROOF = 0.07;
    public static final double FLOOR = 0.07;
    /** Window area as a share of the floor the window share is measured against [Judgement: 12–20%; engineer: fine]. */
    public static final double HOUSE_WINDOW_SHARE = 0.15;
    /** Never less than this share of a house's (unheated stairwells, a neighbour away) [Judgement; engineer: fine]. */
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
        return factor(lengthM, depthM, corner, topFloor, groundFloor, windowsM2, Double.NaN);
    }

    /**
     * As above, with the flat's real floor area (KAN-346, Gál Timea, 2026-12-20): the windows are weighed
     * against it rather than A × B. The walls stay against a house on A × B: where an L-shaped flat's cut-out
     * corner is (inside, or a recess in the outside wall) is not known.
     *
     * @param floorM2 the floor area from the contract; NaN when not given (A × B)
     */
    public static double factor(double lengthM, double depthM, boolean corner, boolean topFloor, boolean groundFloor,
                                double windowsM2, double floorM2) {
        if (!(lengthM > 0) || !(depthM > 0)) return 1;
        double floor = floorM2 > 0 ? floorM2 : lengthM * depthM;
        double outsideWall = corner ? lengthM + depthM : lengthM;
        double walls = WALLS * Math.min(1, outsideWall / (2 * (lengthM + depthM)));
        double windowShare = Double.isNaN(windowsM2) ? HOUSE_WINDOW_SHARE : windowsM2 / floor;
        double windows = WINDOWS * Math.min(2, windowShare / HOUSE_WINDOW_SHARE);
        double f = AIR + walls + windows + (topFloor ? ROOF : 0) + (groundFloor ? FLOOR : 0);
        return Math.max(MIN_FACTOR, Math.min(1, f));
    }
}
