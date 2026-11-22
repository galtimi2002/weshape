package com.weshape.backend.prices;

import com.weshape.backend.calc.Range;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-equipment-prices.md: equipment prices from European shops, converted, no installation. */
@DisplayName("Equipment prices from European shops")
public class InstalledPriceTest {

    public static final CountryTable T = CountryTable.parse(CountryTableTest.CSV + """
            US,USD,1,2024,HIC
            IN,INR,84,2024,LMC
            JP,JPY,150,2024,HIC
            """);

    static final double RON_PER_EUR = 4.6 / 0.93;

    @Test
    @DisplayName("Romania: €0.45–0.90 a watt from European shops, in lei")
    void romania() {
        InstalledPrice.PerWatt p = InstalledPrice.rooftopPvPerWatt("RO", "RON", T);
        assertThat(p.basis()).isEqualTo(InstalledPrice.Basis.REGIONAL);
        assertThat(p.region()).isEqualTo(InstalledPrice.EUROPEAN_SHOPS);
        assertThat(p.currency()).isEqualTo("RON");
        assertThat(p.perWatt().low()).isCloseTo(0.45 * RON_PER_EUR, within(1e-9));
        assertThat(p.perWatt().high()).isCloseTo(0.90 * RON_PER_EUR, within(1e-9));
    }

    @Test
    @DisplayName("outside Europe the same European price, converted: Kenya, Japan, the United States")
    void elsewhere() {
        InstalledPrice.PerWatt ke = InstalledPrice.rooftopPvPerWatt("KE", "KES", T);
        assertThat(ke.basis()).isEqualTo(InstalledPrice.Basis.REGIONAL);
        assertThat(ke.perWatt().low()).isCloseTo(0.45 * 134 / 0.93, within(1e-9));
        assertThat(InstalledPrice.rooftopPvPerWatt("JP", "JPY", T).perWatt().high()).isCloseTo(0.90 * 150 / 0.93, within(1e-9));
        assertThat(InstalledPrice.rooftopPvPerWatt("US", "USD", T).perWatt().low()).isCloseTo(0.45 / 0.93, within(1e-9));
    }

    @Test
    @DisplayName("no rate for the currency: US dollars, said so")
    void missing() {
        InstalledPrice.PerWatt p = InstalledPrice.rooftopPvPerWatt("VE", "VES", T);
        assertThat(p.inUsd()).isTrue();
        assertThat(p.currency()).isEqualTo("USD");
        assertThat(p.perWatt().high()).isCloseTo(0.90 / 0.93, within(1e-9));
    }

    @Test
    @DisplayName("a smaller system: 30% of a 5 kWp system's price is fixed, so 1.3 kWp costs about 1.85× as much a kWp")
    void size() {
        InstalledPrice.PerWatt usd = new InstalledPrice.PerWatt(Range.exactly(1.0), "USD", InstalledPrice.Basis.GLOBAL_BAND,
                "test", false);
        assertThat(InstalledPrice.rooftopPv(usd, 5).typical()).isCloseTo(5000, within(1e-9));
        Range small = InstalledPrice.rooftopPv(usd, 1.3);
        assertThat(small.typical()).isCloseTo(5000 * (0.3 + 0.7 * 1.3 / 5), within(1e-9));
        assertThat(small.typical() / 1300 / (5000 / 5000.0)).isCloseTo(1.85, within(0.01));
    }

    @Test
    @DisplayName("a home battery: €150–500 a kWh from European shops, for every country")
    void battery() {
        InstalledPrice.PerWatt ro = InstalledPrice.batteryPerKwh("RO", "RON", T);
        assertThat(ro.perWatt().low()).isCloseTo(150 * RON_PER_EUR, within(1e-9));
        assertThat(ro.perWatt().high()).isCloseTo(500 * RON_PER_EUR, within(1e-9));
        assertThat(InstalledPrice.batteryPerKwh("KE", "KES", T).perWatt().low()).isCloseTo(150 * 134 / 0.93, within(1e-9));
    }
}
