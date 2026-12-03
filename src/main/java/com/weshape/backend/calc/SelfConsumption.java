package com.weshape.backend.calc;

/**
 * How much of the solar electricity the home uses itself (the rest goes to the grid and is usually
 * worth much less). Our own research (docs/research/self-consumption.md).
 *
 * <p>Anchor: a system that makes about as much in a year as the home uses (ratio 1).
 * <ul>
 *   <li>Without a battery: 28% [P1], just under 30% [P2], 20–33% for homes with a heat pump [P3].</li>
 *   <li>A battery of 0.5–1 kWh per kWp adds 13–24 percentage points [P4]; +19 with 0.6 kWh/kWp [P1];
 *       about +30 with 0.8 kWh/kWp [P2].</li>
 * </ul>
 * Smaller systems, without a battery: measured in 144 households (JRC, Huld, Ruf and Heilscher 2014
 * [P5]): a system making 1/3 of the year's use 60–90% used at home, 1/2 of it 40–60%, all of it 20–40%.
 * Between these points the share is taken on a straight line; below 1/3 it stays at the 1/3 value
 * (on the safe side). Decided with Gál Timea, 2026-11-22.
 * <p>A larger system [Judgement, WeShape] does not raise the kWh used at home, so the share falls as
 * 1 ÷ ratio (on the safe side). Never more than {@link #MAX_SHARE}.
 */
public final class SelfConsumption {

    /** Share used at home without a battery, at ratio 1 [P1][P2][P3]. */
    public static final Range WITHOUT_BATTERY = new Range(0.20, 0.30, 0.41);
    /** Percentage points a battery of at least {@link #FULL_GAIN_KWH_PER_KWP} adds [P1][P2][P4]. */
    public static final Range BATTERY_GAIN = new Range(0.13, 0.20, 0.30);
    /** Battery size from which the full gain counts, kWh per kWp [P4]. */
    public static final double FULL_GAIN_KWH_PER_KWP = 0.5;

    /** Share used at home without a battery when the system makes 1/3 of the year's use [P5]. */
    public static final Range THIRD = new Range(0.60, 0.75, 0.90);
    /** The same at 1/2 of the year's use [P5]. */
    public static final Range HALF = new Range(0.40, 0.50, 0.60);
    /** Some solar electricity is always made when nothing uses it [Judgement, WeShape]. */
    public static final double MAX_SHARE = 0.95;

    private SelfConsumption() {
    }

    /**
     * Share of the solar electricity used at home.
     *
     * @param ratio       solar kWh a year ÷ the home's kWh a year
     * @param kwhPerKwp   usable battery kWh per kWp of panels; 0 without a battery
     */
    public static Range share(double ratio, double kwhPerKwp) {
        if (ratio <= 0) throw new IllegalArgumentException("Ratio must be positive");
        if (kwhPerKwp < 0) throw new IllegalArgumentException("Battery cannot be negative");
        double batteryPart = Math.min(1, kwhPerKwp / FULL_GAIN_KWH_PER_KWP);
        Range base = withoutBattery(Math.min(ratio, 1));
        Range withBattery = base.plus(BATTERY_GAIN.times(batteryPart));
        Range capped = new Range(Math.min(MAX_SHARE, withBattery.low()), Math.min(MAX_SHARE, withBattery.typical()),
                Math.min(MAX_SHARE, withBattery.high()));
        return ratio > 1 ? capped.times(1 / ratio) : capped;
    }

    /** Without a battery, for a ratio up to 1: the measured points, a straight line between them. */
    static Range withoutBattery(double ratio) {
        if (ratio >= 1) return WITHOUT_BATTERY;
        if (ratio <= 1.0 / 3) return THIRD;
        if (ratio <= 0.5) return between(THIRD, HALF, (ratio - 1.0 / 3) / (0.5 - 1.0 / 3));
        return between(HALF, WITHOUT_BATTERY, (ratio - 0.5) / 0.5);
    }

    private static Range between(Range a, Range b, double t) {
        return new Range(a.low() + (b.low() - a.low()) * t, a.typical() + (b.typical() - a.typical()) * t,
                a.high() + (b.high() - a.high()) * t);
    }

    /** kWh of solar electricity used at home in a year. */
    public static Range usedKwh(double solarKwh, double homeKwh, double batteryKwh, double kwp) {
        if (solarKwh < 0 || homeKwh <= 0 || kwp <= 0) throw new IllegalArgumentException("Bad input");
        return share(solarKwh / homeKwh, batteryKwh / kwp).times(solarKwh);
    }

    /** kWh sent to the grid in a year: solar minus what the home used. */
    public static Range exportedKwh(double solarKwh, double homeKwh, double batteryKwh, double kwp) {
        Range used = usedKwh(solarKwh, homeKwh, batteryKwh, kwp);
        return new Range(solarKwh - used.high(), solarKwh - used.typical(), solarKwh - used.low());
    }
}
