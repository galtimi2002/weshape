package com.weshape.backend.calc;

/**
 * A year of use from the bills of three months, by the season of those months and the climate of
 * the place (decided with Gál Timea, 2026-11-21: docs/decisions/2026-11-21-baseline-today.md).
 *
 * <p>Each month's share of the year is a part that is the same every month and parts that follow
 * the month's heating or cooling need (its share of the year's degree days, {@link DegreeDays}).
 * The three months' use divided by their shares together gives the year.
 * <ul>
 *   <li><b>Gas</b> for heating and hot water: a quarter the same every month (hot water, as in the
 *       sample report), three quarters following the heating need. Only heating: all of it follows
 *       the heating need. Only hot water: the same every month.</li>
 *   <li><b>Electricity</b>: 80% the same every month, 10% following the heating need (light and
 *       heating in winter), 10% following the cooling need (fans and air conditioning)
 *       [Judgement, WeShape; to be checked by the expert].</li>
 * </ul>
 * Where a place hardly needs heating over the year (under {@link #FLAT_HDD_YEAR} degree days), its
 * months' shares are taken as equal: a few degree days spread unevenly would otherwise blow up the
 * odd month. The same for cooling (under {@link #FLAT_CDD_YEAR}) [Judgement, WeShape].
 *
 * <p>If the three months hold less than {@link #MIN_HEATING_SHARE} of the year's heating need (e.g.
 * summer bills), the heating cannot be seen in them: then only the hot water is worked out from the
 * bills, and the heating comes from the building ({@code HeatDemand}), as decided.
 */
public final class YearFromMonths {

    /** Hot water's part of gas used for both heating and hot water (as in the sample report). */
    public static final double GAS_HOT_WATER_SHARE = 0.25;

    static final double ELECTRICITY_FLAT = 0.80;
    static final double ELECTRICITY_HEATING = 0.10;
    static final double ELECTRICITY_COOLING = 0.10;

    /** Below this many heating degree days a year, the months count as equal for heating. */
    static final double FLAT_HDD_YEAR = 100;
    /** Below this many cooling degree days a year, the months count as equal for cooling. */
    static final double FLAT_CDD_YEAR = 50;
    /** The three months must hold at least this share of the year's heating to see the heating in them. */
    static final double MIN_HEATING_SHARE = 0.10;

    private YearFromMonths() {
    }

    /**
     * Gas for a year.
     *
     * @param heatingSeen whether the heating could be read from these months; when not, {@code year}
     *                    is the hot water alone (0 with heating only), and the heating is to come
     *                    from the building
     * @param hotWaterYear the hot-water part of the year (0 when gas is not used for hot water)
     */
    public record Gas(double year, double hotWaterYear, boolean heatingSeen) {
    }

    /**
     * @param amounts  the use of each of the three months (any unit; the year comes in the same unit)
     * @param months   which months they are, 0 = January
     * @param hdd      the place's heating degree days of each month
     */
    public static Gas gas(double[] amounts, int[] months, double[] hdd, boolean heating, boolean hotWater) {
        check(amounts, months);
        double observed = sum(amounts);
        double flat = months.length / 12.0;
        double heat = share(hdd, months, FLAT_HDD_YEAR);
        if (!heating) {
            double year = observed / flat;
            return new Gas(year, hotWater ? year : 0, true);
        }
        if (heat < MIN_HEATING_SHARE) {
            if (!hotWater) return new Gas(0, 0, false);
            // Little heating in these months: what was used is taken as hot water.
            double hot = observed / flat;
            return new Gas(hot, hot, false);
        }
        if (!hotWater) return new Gas(observed / heat, 0, true);
        double year = observed / (GAS_HOT_WATER_SHARE * flat + (1 - GAS_HOT_WATER_SHARE) * heat);
        return new Gas(year, GAS_HOT_WATER_SHARE * year, true);
    }

    /** Electricity for a year, from three months (any unit). */
    public static double electricity(double[] amounts, int[] months, double[] hdd, double[] cdd) {
        check(amounts, months);
        double flat = months.length / 12.0;
        double part = ELECTRICITY_FLAT * flat
                + ELECTRICITY_HEATING * share(hdd, months, FLAT_HDD_YEAR)
                + ELECTRICITY_COOLING * share(cdd, months, FLAT_CDD_YEAR);
        return sum(amounts) / part;
    }

    /** The months' share of the year's degree days; equal shares where the year has hardly any. */
    static double share(double[] degreeDays, int[] months, double flatBelow) {
        double year = DegreeDays.sum(degreeDays);
        if (year < flatBelow) return months.length / 12.0;
        double s = 0;
        for (int m : months) s += degreeDays[m];
        return s / year;
    }

    private static void check(double[] amounts, int[] months) {
        if (amounts.length != months.length || months.length == 0) {
            throw new IllegalArgumentException("One amount for each month");
        }
        for (int m : months) {
            if (m < 0 || m > 11) throw new IllegalArgumentException("A month from 0 to 11");
        }
        for (double a : amounts) {
            if (!(a >= 0) || !Double.isFinite(a)) throw new IllegalArgumentException("An amount is not a number of 0 or more");
        }
    }

    private static double sum(double[] values) {
        double s = 0;
        for (double v : values) s += v;
        return s;
    }
}
