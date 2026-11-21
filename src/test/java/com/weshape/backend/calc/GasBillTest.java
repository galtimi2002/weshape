package com.weshape.backend.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Gas from the bill, in any unit, as kWh")
class GasBillTest {

    private static final double E = 1e-9;

    @Test
    @DisplayName("kWh stays, MJ ÷ 3.6, a therm is 29.3071 kWh: exact, whatever the country")
    void energyUnits() {
        assertThat(GasBill.kwh(1000, GasBill.Unit.KWH, "HU").typical()).isEqualTo(1000);
        assertThat(GasBill.kwh(3600, GasBill.Unit.MJ, "HU").typical()).isCloseTo(1000, within(E));
        assertThat(GasBill.kwh(10, GasBill.Unit.THERM, "US").typical()).isCloseTo(293.071, within(E));
        Range mj = GasBill.kwh(3600, GasBill.Unit.MJ, "HU");
        assertThat(mj.low()).isEqualTo(mj.high());
    }

    @Test
    @DisplayName("m³ depend on the country: a Hungarian m³ holds less than a British one")
    void cubicMetresByCountry() {
        double hu = GasBill.kwh(100, GasBill.Unit.M3, "HU").typical();
        double gb = GasBill.kwh(100, GasBill.Unit.M3, "gb").typical();
        assertThat(hu).isBetween(900.0, 1000.0); // about 34 MJ/m³
        assertThat(gb).isBetween(1080.0, 1130.0); // about 39.5 MJ/m³
        assertThat(hu).isLessThan(gb);
    }

    @Test
    @DisplayName("an unknown or missing country falls back to European H-gas")
    void fallback() {
        assertThat(GasBill.kwhPerM3("ZZ")).isEqualTo(GasBill.DEFAULT_KWH_PER_M3);
        assertThat(GasBill.kwhPerM3(null)).isEqualTo(GasBill.DEFAULT_KWH_PER_M3);
    }

    @Test
    @DisplayName("a CCF is 100 cubic feet, 2.83 m³")
    void ccf() {
        Range ccf = GasBill.kwh(1, GasBill.Unit.CCF, "US");
        Range m3 = GasBill.kwh(GasBill.M3_PER_CCF, GasBill.Unit.M3, "US");
        assertThat(ccf.typical()).isCloseTo(m3.typical(), within(E));
        // About a therm: US gas is about 1,037 BTU per cubic foot.
        assertThat(ccf.typical()).isBetween(29.0, 31.0);
    }

    @Test
    @DisplayName("every country's span is in order and plausible")
    void table() {
        GasBill.KWH_PER_M3.forEach((c, r) -> {
            assertThat(r.low()).as(c).isLessThanOrEqualTo(r.typical());
            assertThat(r.typical()).as(c).isLessThanOrEqualTo(r.high());
            assertThat(r.low()).as(c).isGreaterThanOrEqualTo(8.0);
            assertThat(r.high()).as(c).isLessThanOrEqualTo(12.5); // France: up to 12.5 (Energie-Info)
        });
    }

    @Test
    @DisplayName("negative amounts are refused")
    void negative() {
        assertThatThrownBy(() -> GasBill.kwh(-1, GasBill.Unit.KWH, "HU")).isInstanceOf(IllegalArgumentException.class);
    }
}
