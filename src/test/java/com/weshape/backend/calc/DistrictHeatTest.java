package com.weshape.backend.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("District heating from the bill: kWh, MWh, GJ, Gcal")
class DistrictHeatTest {

    @Test
    @DisplayName("a GJ is 277.78 kWh, a Gcal 1,163 kWh, an MWh 1,000 kWh")
    void units() {
        assertThat(DistrictHeat.kwh(500, DistrictHeat.Unit.KWH)).isEqualTo(500);
        assertThat(DistrictHeat.kwh(1, DistrictHeat.Unit.MWH)).isEqualTo(1000);
        assertThat(DistrictHeat.kwh(1, DistrictHeat.Unit.GJ)).isCloseTo(277.778, within(1e-3));
        assertThat(DistrictHeat.kwh(1, DistrictHeat.Unit.GCAL)).isCloseTo(1163.0, within(0.01));
        // A Romanian winter month of 1.2 Gcal is about 1,400 kWh.
        assertThat(DistrictHeat.kwh(1.2, DistrictHeat.Unit.GCAL)).isBetween(1390.0, 1400.0);
    }

    @Test
    @DisplayName("negative amounts are refused")
    void negative() {
        assertThatThrownBy(() -> DistrictHeat.kwh(-1, DistrictHeat.Unit.GJ)).isInstanceOf(IllegalArgumentException.class);
    }
}
