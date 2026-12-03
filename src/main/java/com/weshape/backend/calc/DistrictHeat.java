package com.weshape.backend.calc;

/**
 * District heating from the bill (decided with Gál Timea, 2026-11-21): the heat a month in the unit on the
 * bill, Gcal in Romania, GJ in Hungary, MWh or kWh elsewhere, turned into kWh. Where the bill does not
 * say (paid by m² or a flat fee), only the amount paid is known.
 */
public final class DistrictHeat {

    /** The unit of the heat on the bill. */
    public enum Unit { KWH, MWH, GJ, GCAL }

    /** kWh in a GJ: 10⁹ J ÷ 3.6 × 10⁶ J. */
    public static final double KWH_PER_GJ = 1000 / 3.6;
    /** kWh in a Gcal (international table calorie): 4.1868 GJ. */
    public static final double KWH_PER_GCAL = 4.1868 * KWH_PER_GJ;

    private DistrictHeat() {
    }

    public static double kwh(double amount, Unit unit) {
        if (!(amount >= 0)) throw new IllegalArgumentException("Heat cannot be negative");
        return switch (unit) {
            case KWH -> amount;
            case MWH -> amount * 1000;
            case GJ -> amount * KWH_PER_GJ;
            case GCAL -> amount * KWH_PER_GCAL;
        };
    }
}
