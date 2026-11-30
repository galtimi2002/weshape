package com.weshape.backend.calc;

/**
 * Where the sun is in the sky, by solar time (noon: the sun due south in the north, due north in
 * the south), so no time zone or summer time is needed. The usual textbook formulas: declination
 * after Cooper (1969), elevation and azimuth from the hour angle [Duffie &amp; Beckman, Solar
 * Engineering of Thermal Processes, ch. 1]. Accurate to about a degree, which is enough for shade
 * from buildings and trees.
 */
public final class SunPath {

    /** Days in each month of a common year, January first. */
    public static final int[] MONTH_DAYS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    private SunPath() {
    }

    /** The sun's declination on day [day] of the year (1 = 1 January), degrees. */
    public static double declinationDeg(int day) {
        return 23.45 * Math.sin(Math.toRadians(360.0 * (284 + day) / 365));
    }

    /**
     * The sun at [solarHour] (0–24, 12 = solar noon) on day [day], at latitude [latDeg]:
     * {elevation degrees above the horizon, compass azimuth degrees (0 north, 90 east, 180 south)}.
     */
    public static double[] position(double latDeg, int day, double solarHour) {
        double phi = Math.toRadians(latDeg), delta = Math.toRadians(declinationDeg(day));
        double h = Math.toRadians(15 * (solarHour - 12));
        double sinEl = Math.sin(phi) * Math.sin(delta) + Math.cos(phi) * Math.cos(delta) * Math.cos(h);
        double el = Math.asin(Math.max(-1, Math.min(1, sinEl)));
        double az = Math.toDegrees(Math.atan2(Math.sin(h), Math.cos(h) * Math.sin(phi) - Math.tan(delta) * Math.cos(phi))) + 180;
        return new double[] {Math.toDegrees(el), (az % 360 + 360) % 360};
    }

    /**
     * Direct sunlight on a surface facing the sun under a clear sky, W/m², by the sun's height
     * (Meinel &amp; Meinel 1976: 1353 × 0.7^(AM^0.678), AM the air mass ≈ 1 ÷ sin(elevation)); used
     * only to weigh the hours against each other.
     */
    public static double clearBeam(double elevationDeg) {
        if (elevationDeg <= 0) return 0;
        double am = 1 / Math.sin(Math.toRadians(Math.max(elevationDeg, 0.5)));
        return 1353 * Math.pow(0.7, Math.pow(am, 0.678));
    }

    /** The month (0 = January) of day [day] of a common year. */
    public static int month(int day) {
        int d = day;
        for (int m = 0; m < 12; m++) {
            if (d <= MONTH_DAYS[m]) return m;
            d -= MONTH_DAYS[m];
        }
        return 11;
    }
}
