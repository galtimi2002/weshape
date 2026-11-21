package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-21-baseline-today.md: from three months of bills to a year. */
@DisplayName("Degree days and a year from three months")
class YearFromMonthsTest {

    /** About the monthly averages of Cluj-Napoca (°C), January first. */
    static final double[] CLUJ = {-1.5, 0.5, 5, 10.5, 15, 19.5, 21.5, 21, 15.5, 10, 4.5, -0.5};
    /** Riyadh: hardly any heating, a long hot summer. */
    static final double[] RIYADH = {15, 17.5, 22, 27, 32.5, 35.5, 36.5, 36.5, 33.5, 28, 21, 16.5};
    /** Lagos: warm and even all year. */
    static final double[] LAGOS = {27.5, 28.5, 28.5, 28, 27.5, 26, 25.5, 25.5, 26, 26.5, 27.5, 27.5};

    private static final int[] JAN_MAR = {0, 1, 2};
    private static final int[] JUN_AUG = {5, 6, 7};
    private static final int[] OCT_DEC = {9, 10, 11};

    @Test
    @DisplayName("Hitchin: far below the base it is days × the gap; at the base N/k; above it a little, never below 0")
    void hitchin() {
        assertThat(DegreeDays.hitchin(31, 15)).isCloseTo(31 * 15, within(0.05)); // 465 / (1 - e^-10.65) = 465.011
        assertThat(DegreeDays.hitchin(30, 0)).isCloseTo(30 / 0.71, within(1e-9));
        assertThat(DegreeDays.hitchin(31, -6)).isBetween(2.0, 3.0); // 186 / (e^4.26 − 1) = 2.7
    }

    @Test
    @DisplayName("Cluj: about 2,540 heating degree days a year, January the most, July almost none; little cooling")
    void cluj() {
        double[] hdd = DegreeDays.heating(CLUJ);
        assertThat(DegreeDays.sum(hdd)).isCloseTo(2539, within(2.0));
        assertThat(hdd[0]).isCloseTo(527, within(1.0));
        assertThat(hdd[6]).isLessThan(5);
        assertThat(DegreeDays.sum(DegreeDays.cooling(CLUJ))).isCloseTo(85, within(2.0));
    }

    @Test
    @DisplayName("gas for heating and hot water in Cluj: 650 m³ from January to March is about 1,480 m³ a year, not 2,600")
    void gasWinter() {
        var g = YearFromMonths.gas(new double[] {250, 220, 180}, JAN_MAR, DegreeDays.heating(CLUJ), true, true);
        assertThat(g.heatingSeen()).isTrue();
        assertThat(g.year()).isCloseTo(1479, within(1.0));
        assertThat(g.hotWaterYear()).isCloseTo(0.25 * g.year(), within(1e-9));
    }

    @Test
    @DisplayName("the same home's autumn bills give a year of the same size")
    void gasAutumn() {
        var g = YearFromMonths.gas(new double[] {150, 230, 260}, OCT_DEC, DegreeDays.heating(CLUJ), true, true);
        assertThat(g.year()).isCloseTo(1788, within(1.0));
    }

    @Test
    @DisplayName("summer gas bills: the heating cannot be seen; what was used counts as hot water, the heating comes from the building")
    void gasSummer() {
        double[] hdd = DegreeDays.heating(CLUJ);
        var g = YearFromMonths.gas(new double[] {30, 28, 30}, JUN_AUG, hdd, true, true);
        assertThat(g.heatingSeen()).isFalse();
        assertThat(g.year()).isCloseTo(88 * 4, within(1e-9));
        assertThat(g.hotWaterYear()).isEqualTo(g.year());

        var heatingOnly = YearFromMonths.gas(new double[] {0, 0, 0}, JUN_AUG, hdd, true, false);
        assertThat(heatingOnly.heatingSeen()).isFalse();
        assertThat(heatingOnly.year()).isZero();
    }

    @Test
    @DisplayName("gas only for heating follows the heating need alone; only for hot water it is the same every month")
    void gasOneUse() {
        double[] hdd = DegreeDays.heating(CLUJ);
        double share = YearFromMonths.share(hdd, JAN_MAR, YearFromMonths.FLAT_HDD_YEAR);
        var heating = YearFromMonths.gas(new double[] {250, 220, 180}, JAN_MAR, hdd, true, false);
        assertThat(heating.year()).isCloseTo(650 / share, within(1e-9));
        assertThat(heating.hotWaterYear()).isZero();
        var hotWater = YearFromMonths.gas(new double[] {30, 28, 30}, JAN_MAR, hdd, false, true);
        assertThat(hotWater.year()).isCloseTo(352, within(1e-9));
    }

    @Test
    @DisplayName("where no heating is needed (Lagos) the months are equal: three months × 4")
    void warmPlace() {
        var g = YearFromMonths.gas(new double[] {30, 30, 30}, JAN_MAR, DegreeDays.heating(LAGOS), true, true);
        assertThat(g.year()).isCloseTo(360, within(1e-9));
    }

    @Test
    @DisplayName("electricity: Cluj in winter about × 4; Cluj in summer less; Riyadh's hot summer well under × 4")
    void electricity() {
        double[] hdd = DegreeDays.heating(CLUJ);
        double[] cdd = DegreeDays.cooling(CLUJ);
        assertThat(YearFromMonths.electricity(new double[] {420, 390, 360}, JAN_MAR, hdd, cdd)).isCloseTo(4675, within(1.0));
        assertThat(YearFromMonths.electricity(new double[] {300, 300, 300}, JUN_AUG, hdd, cdd)).isCloseTo(3038, within(1.0));
        double riyadh = YearFromMonths.electricity(new double[] {900, 900, 900}, JUN_AUG,
                DegreeDays.heating(RIYADH), DegreeDays.cooling(RIYADH));
        assertThat(riyadh).isCloseTo(10617, within(2.0));
    }

    @Test
    @DisplayName("the shares of all twelve months make the whole year")
    void sharesMakeAYear() {
        int[] all = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        assertThat(YearFromMonths.share(DegreeDays.heating(CLUJ), all, 100)).isCloseTo(1, within(1e-12));
        double[] twelve = new double[12];
        java.util.Arrays.fill(twelve, 100);
        assertThat(YearFromMonths.electricity(twelve, all, DegreeDays.heating(CLUJ), DegreeDays.cooling(CLUJ)))
                .isCloseTo(1200, within(1e-9));
    }

    @Test
    @DisplayName("an amount for each month, months 0–11, amounts of 0 or more")
    void wrongInput() {
        double[] hdd = DegreeDays.heating(CLUJ);
        assertThatThrownBy(() -> YearFromMonths.gas(new double[] {1, 2}, JAN_MAR, hdd, true, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> YearFromMonths.gas(new double[] {1, 2, 3}, new int[] {0, 1, 12}, hdd, true, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> YearFromMonths.electricity(new double[] {1, -2, 3}, JAN_MAR, hdd, hdd))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
