package com.weshape.backend.calc;

/**
 * How much heating and cooling each month of the year needs at a place: degree days, from the
 * average temperature of each month (decided with Gál Timea, 2026-11-21:
 * docs/decisions/2026-11-21-baseline-today.md).
 *
 * <p>With only the monthly average known, Hitchin's formula gives the degree days a month has when
 * its days scatter around that average as usual [Hitchin 1983]:
 * <pre>
 *   HDD = N × (Tb − Tm) / (1 − e^(−k (Tb − Tm)))     (and N / k when Tm = Tb)
 * </pre>
 * with N the days of the month, Tm its average and k = 0.71 per °C, the value Hitchin fitted for
 * Britain [Hitchin 1983]; so a month a little above the base still gets some heating days, as it
 * should. Cooling the same way, from the other side.
 *
 * <p>Bases: heating from 15.5 °C, the usual base for buildings in Britain and Ireland [CIBSE TM41];
 * cooling from 22 °C [Judgement, WeShape]. Only the shape over the year is used (which months need
 * how much), so the exact bases matter little; to be checked by the expert.
 *
 * <p>[Hitchin 1983] E. R. Hitchin, "Estimating monthly degree-days", Building Services Engineering
 * Research and Technology 4 (4): 159–162. [CIBSE TM41] CIBSE TM41:2006, Degree-days: theory and
 * application.
 */
public final class DegreeDays {

    public static final double HEATING_BASE_C = 15.5;
    public static final double COOLING_BASE_C = 22.0;
    static final double K = 0.71;

    /** Days in each month; February with the leap day spread over four years. */
    static final double[] DAYS = {31, 28.25, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    private DegreeDays() {
    }

    /** Heating degree days of each month, from the average temperature of each month (°C). */
    public static double[] heating(double[] monthlyMeanC) {
        double[] out = new double[12];
        for (int m = 0; m < 12; m++) out[m] = hitchin(DAYS[m], HEATING_BASE_C - monthlyMeanC[m]);
        return out;
    }

    /** Cooling degree days of each month, from the average temperature of each month (°C). */
    public static double[] cooling(double[] monthlyMeanC) {
        double[] out = new double[12];
        for (int m = 0; m < 12; m++) out[m] = hitchin(DAYS[m], monthlyMeanC[m] - COOLING_BASE_C);
        return out;
    }

    /** N × d / (1 − e^(−k d)), d the gap below the base (negative: above it). */
    static double hitchin(double days, double d) {
        if (Math.abs(d) < 1e-9) return days / K;
        return days * d / (1 - Math.exp(-K * d));
    }

    public static double sum(double[] monthly) {
        double s = 0;
        for (double v : monthly) s += v;
        return s;
    }
}
