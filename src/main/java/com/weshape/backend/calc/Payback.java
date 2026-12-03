package com.weshape.backend.calc;

/**
 * Payback and the cash of the years, decided with Gál Timea (docs/decisions/2026-11-14-payback-precision.md,
 * docs/decisions/2026-11-22-rooftop-solar.md):
 *
 * <ul>
 *   <li>the price and the saving are uncertain separately, so their ranges are combined
 *       statistically (in quadrature on a log scale), not end to end;</li>
 *   <li>the energy price rises {@link #PRICE_GROWTH} a year from the person's own price today, and the
 *       panels make {@link #PV_DEGRADATION} less each year;</li>
 *   <li>a part may need replacing during the years (the inverter in year 12), paid that year.</li>
 * </ul>
 */
public final class Payback {

    /** The energy price rises this much a year [Decided with Gál Timea, 2026-11-22]. */
    public static final double PRICE_GROWTH = 0.03;
    /** Solar panels make about 0.5% less each year [expert input, section 11: 0.5–0.8%]. */
    public static final double PV_DEGRADATION = 0.005;
    /** Years counted for the cash. */
    public static final int YEARS = 20;

    private Payback() {
    }

    /**
     * Simple payback, price ÷ first year's saving, with the two uncertainties combined in quadrature
     * on a log scale. Null when there is no saving.
     */
    public static Range simple(Range price, Range savingPerYear) {
        if (!(savingPerYear.typical() > 0) || !(price.typical() > 0)) return null;
        double typical = price.typical() / savingPerYear.typical();
        double priceUp = ln(price.high() / price.typical());
        double priceDown = ln(price.typical() / price.low());
        double savingUp = ln(savingPerYear.high() / savingPerYear.typical());
        double savingDown = savingPerYear.low() > 0 ? ln(savingPerYear.typical() / savingPerYear.low()) : 5;
        double longer = Math.sqrt(priceUp * priceUp + savingDown * savingDown);
        double shorter = Math.sqrt(priceDown * priceDown + savingUp * savingUp);
        return new Range(typical * Math.exp(-shorter), typical, typical * Math.exp(longer));
    }

    /**
     * Years until the savings, rising with the price and falling with the panels, have paid the price
     * and any replacement: the year counted in fractions. Null when that is not within {@link #YEARS}.
     *
     * @param degradation  the share lost each year (0 for what does not wear like panels)
     * @param replaceYear  the year a part is bought again (0 for none)
     * @param replaceCost  its cost
     */
    public static Double years(double price, double firstYearSaving, double degradation, int replaceYear,
                               double replaceCost) {
        double paid = 0;
        double cost = price;
        for (int y = 1; y <= YEARS; y++) {
            if (y == replaceYear) cost += replaceCost;
            double saving = yearSaving(firstYearSaving, degradation, y);
            if (paid + saving >= cost) return y - 1 + (cost - paid) / saving;
            paid += saving;
        }
        return null;
    }

    /** The cash after {@link #YEARS} years: all the savings minus the price and the replacement. */
    public static double netCash(double price, double firstYearSaving, double degradation, int replaceYear,
                                 double replaceCost) {
        double total = -price - (replaceYear > 0 && replaceYear <= YEARS ? replaceCost : 0);
        for (int y = 1; y <= YEARS; y++) total += yearSaving(firstYearSaving, degradation, y);
        return total;
    }

    /** The saving of year {@code y} (1 = the first). */
    public static double yearSaving(double firstYearSaving, double degradation, int y) {
        return firstYearSaving * Math.pow((1 + PRICE_GROWTH) * (1 - degradation), y - 1);
    }

    private static double ln(double v) {
        return v > 0 ? Math.log(v) : 0;
    }
}
