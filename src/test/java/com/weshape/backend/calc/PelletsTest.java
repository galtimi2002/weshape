package com.weshape.backend.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Pellets in bags, kg, tonnes and US tons")
class PelletsTest {

    private static final double E = 1e-9;

    @Test
    @DisplayName("bags: 15 kg in Europe, 40 lb (18.14 kg) in the US, or the size typed")
    void bags() {
        assertThat(Pellets.kg(10, Pellets.Unit.BAG, Pellets.EU_BAG_KG)).isCloseTo(150, within(E));
        assertThat(Pellets.US_BAG_KG).isCloseTo(18.1436948, within(1e-6));
        assertThat(Pellets.kg(2, Pellets.Unit.BAG, 25)).isCloseTo(50, within(E));
    }

    @Test
    @DisplayName("weights: kg, a tonne is 1,000 kg, a US ton 907.18 kg (50 bags of 40 lb)")
    void weights() {
        assertThat(Pellets.kg(800, Pellets.Unit.KG, 0)).isEqualTo(800);
        assertThat(Pellets.kg(2, Pellets.Unit.TONNE, 0)).isEqualTo(2000);
        assertThat(Pellets.SHORT_TON_KG).isCloseTo(907.18474, within(1e-6));
        assertThat(Pellets.kg(1, Pellets.Unit.SHORT_TON, 0))
                .isCloseTo(Pellets.kg(50, Pellets.Unit.BAG, Pellets.US_BAG_KG), within(1e-9));
    }

    @Test
    @DisplayName("energy: about 5 kWh a kg, so a tonne is 5,000 kWh in any unit")
    void energy() {
        assertThat(Pellets.kwh(1, Pellets.Unit.TONNE, 0)).isCloseTo(5000, within(E));
        assertThat(Pellets.kwh(1000, Pellets.Unit.KG, 0)).isCloseTo(5000, within(E));
        assertThat(Pellets.kwh(66, Pellets.Unit.BAG, 15)).isCloseTo(4950, within(E)); // a pallet
    }

    @Test
    @DisplayName("negative amounts and weightless bags are refused")
    void refused() {
        assertThatThrownBy(() -> Pellets.kg(-1, Pellets.Unit.KG, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Pellets.kg(3, Pellets.Unit.BAG, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
