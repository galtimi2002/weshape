package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("A flat's heating by where it is in the block")
class FlatPositionTest {

    @Test
    @DisplayName("the shares of a house's heat loss add up to all of it")
    void shares() {
        assertThat(FlatPosition.AIR + FlatPosition.WINDOWS + FlatPosition.WALLS + FlatPosition.ROOF + FlatPosition.FLOOR)
                .isCloseTo(1, within(1e-12));
    }

    @Test
    @DisplayName("a flat between others: fresh air, one outside wall and its windows; about 45% of a house")
    void middle() {
        double f = FlatPosition.factor(10, 8, false, false, false, 6);
        double expected = FlatPosition.AIR + FlatPosition.WALLS * 10 / 36 + FlatPosition.WINDOWS * (6.0 / 80 / 0.15);
        assertThat(f).isCloseTo(expected, within(1e-12));
        assertThat(f).isBetween(0.44, 0.46); // 22% + 40% × 10/36 + 24% × (6/80 ÷ 0.15)
    }

    @Test
    @DisplayName("a corner, the top floor and the ground floor each need more")
    void more() {
        double middle = FlatPosition.factor(10, 8, false, false, false, 6);
        assertThat(FlatPosition.factor(10, 8, true, false, false, 6)).isCloseTo(middle + FlatPosition.WALLS * 8 / 36, within(1e-12));
        assertThat(FlatPosition.factor(10, 8, false, true, false, 6)).isCloseTo(middle + FlatPosition.ROOF, within(1e-12));
        assertThat(FlatPosition.factor(10, 8, false, false, true, 6)).isCloseTo(middle + FlatPosition.FLOOR, within(1e-12));
    }

    @Test
    @DisplayName("never under 35%, never over a house; no windows drawn: a house's usual share")
    void limits() {
        assertThat(FlatPosition.factor(4, 20, false, false, false, 0)).isEqualTo(FlatPosition.MIN_FACTOR);
        assertThat(FlatPosition.factor(6, 6, true, true, true, 40)).isEqualTo(1);
        assertThat(FlatPosition.factor(10, 8, false, false, false, Double.NaN))
                .isCloseTo(FlatPosition.AIR + FlatPosition.WALLS * 10 / 36 + FlatPosition.WINDOWS, within(1e-12));
    }

    @Test
    @DisplayName("KAN-346: the windows against the real floor area (12 m² on 60 m² is 20%, not 15% of 10 × 8)")
    void realFloorArea() {
        double box = FlatPosition.factor(10, 8, false, false, false, 12);
        double real = FlatPosition.factor(10, 8, false, false, false, 12, 60);
        assertThat(real - box).isCloseTo(FlatPosition.WINDOWS * (12.0 / 60 - 12.0 / 80) / FlatPosition.HOUSE_WINDOW_SHARE,
                within(1e-12));
        assertThat(FlatPosition.factor(10, 8, false, false, false, 12, Double.NaN)).isEqualTo(box);
    }
}
