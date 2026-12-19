package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** KAN-215: the floor over an unheated basement, the engineer's TABULA factors with Fx 0.6, by the app's periods. */
@DisplayName("Heat demand: the floor over a basement")
class HeatDemandFloorTest {

    @Test
    @DisplayName("one row: 0.93 → 1 − 0.07 × 0.6 ÷ 0.5 = 0.916; the app's periods average the rows they span")
    void floorFactor() {
        assertThat(HeatDemand.cellarRow(0, true)).isCloseTo(0.916, within(1e-9));
        assertThat(HeatDemand.cellarRow(4, false)).isCloseTo(1.0, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.BEFORE_1960, HeatDemand.Floor.CELLAR_UNINSULATED)).isCloseTo(0.964, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.BEFORE_1960, HeatDemand.Floor.CELLAR_INSULATED)).isCloseTo(0.910, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.FROM_1960, HeatDemand.Floor.CELLAR_UNINSULATED)).isCloseTo(0.970, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.FROM_1960, HeatDemand.Floor.CELLAR_INSULATED)).isCloseTo(0.916, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.FROM_1990, HeatDemand.Floor.CELLAR_UNINSULATED)).isCloseTo(0.994, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.FROM_1990, HeatDemand.Floor.CELLAR_INSULATED)).isCloseTo(0.964, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.FROM_2010, HeatDemand.Floor.CELLAR_INSULATED)).isCloseTo(0.988, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.UNKNOWN, HeatDemand.Floor.CELLAR_UNINSULATED)).isCloseTo(0.9784, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.UNKNOWN, HeatDemand.Floor.CELLAR_INSULATED)).isCloseTo(0.9352, within(1e-9));
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.BEFORE_1960, HeatDemand.Floor.SLAB)).isEqualTo(1.0);
        assertThat(HeatDemand.floorFactor(HeatDemand.Era.BEFORE_1960, HeatDemand.Floor.CELLAR_HEATED)).isEqualTo(1.0);
    }
}
