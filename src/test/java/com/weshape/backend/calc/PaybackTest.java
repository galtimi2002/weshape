package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-14-payback-precision.md, docs/decisions/2026-11-22-rooftop-solar.md. */
@DisplayName("Payback and the cash of 20 years")
class PaybackTest {

    @Test
    @DisplayName("simple payback: the ranges combine in quadrature on a log scale, narrower than end to end")
    void simple() {
        Range price = new Range(8000, 10000, 12000);
        Range saving = new Range(800, 1000, 1250);
        Range p = Payback.simple(price, saving);
        assertThat(p.typical()).isCloseTo(10, within(1e-9));
        double up = Math.sqrt(Math.pow(Math.log(1.2), 2) + Math.pow(Math.log(1.25), 2));
        assertThat(p.high()).isCloseTo(10 * Math.exp(up), within(1e-9));
        assertThat(p.high()).isLessThan(12000.0 / 800); // end to end would be 15
        assertThat(p.low()).isGreaterThan(8000.0 / 1250); // end to end would be 6.4
        assertThat(Payback.simple(price, Range.exactly(0))).isNull();
    }

    @Test
    @DisplayName("with the price +3% a year and the panels −0.5% a year, a 10-year simple payback comes in about 9.0 years")
    void growing() {
        // Year y saves 1,000 × (1.03 × 0.995)^(y−1).
        assertThat(Payback.yearSaving(1000, 0.005, 1)).isEqualTo(1000);
        assertThat(Payback.yearSaving(1000, 0.005, 2)).isCloseTo(1024.85, within(0.01));
        double years = Payback.years(10000, 1000, 0.005, 0, 0);
        double sum = 0;
        int whole = 0;
        while (sum + Payback.yearSaving(1000, 0.005, whole + 1) < 10000) sum += Payback.yearSaving(1000, 0.005, ++whole);
        assertThat(years).isCloseTo(whole + (10000 - sum) / Payback.yearSaving(1000, 0.005, whole + 1), within(1e-9));
        assertThat(years).isBetween(9.0, 9.1);
    }

    @Test
    @DisplayName("a replacement in year 12 is paid that year; beyond 20 years there is no payback")
    void replacement() {
        // 15,000 is paid back in year 13, so the replacement of year 12 delays it.
        double without = Payback.years(15000, 1000, 0, 0, 0);
        double with = Payback.years(15000, 1000, 0, 12, 1500);
        assertThat(without).isBetween(12.0, 13.0);
        assertThat(with).isGreaterThan(without);
        assertThat(Payback.years(40000, 1000, 0.005, 0, 0)).isNull();
        double net = Payback.netCash(10000, 1000, 0, 12, 1500);
        double savings = 0;
        for (int y = 1; y <= 20; y++) savings += 1000 * Math.pow(1.03, y - 1);
        assertThat(net).isCloseTo(savings - 11500, within(1e-6));
    }
}
