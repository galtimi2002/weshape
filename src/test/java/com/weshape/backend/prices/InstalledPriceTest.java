package com.weshape.backend.prices;

import com.weshape.backend.calc.Range;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-rooftop-solar.md: the expert's installed bands, by region or income group. */
@DisplayName("Installed prices from the expert's bands")
public class InstalledPriceTest {

    public static final CountryTable T = CountryTable.parse(CountryTableTest.CSV + """
            US,USD,1,2024,HIC
            IN,INR,84,2024,LMC
            JP,JPY,150,2024,HIC
            """);

    @Test
    @DisplayName("Romania: Central and Eastern Europe, €0.80–1.20 a watt, in lei")
    void romania() {
        InstalledPrice.PerWatt p = InstalledPrice.rooftopPvPerWatt("RO", "RON", T);
        assertThat(p.basis()).isEqualTo(InstalledPrice.Basis.REGIONAL);
        assertThat(p.region()).isEqualTo("Central and Eastern Europe");
        assertThat(p.currency()).isEqualTo("RON");
        double ronPerEur = 4.6 / 0.93;
        assertThat(p.perWatt().low()).isCloseTo(0.80 * ronPerEur, within(1e-9));
        assertThat(p.perWatt().high()).isCloseTo(1.20 * ronPerEur, within(1e-9));
    }

    @Test
    @DisplayName("Kenya (lower-middle income, no regional example): the low band, $0.5–1.0 a watt")
    void kenya() {
        InstalledPrice.PerWatt p = InstalledPrice.rooftopPvPerWatt("KE", "KES", T);
        assertThat(p.basis()).isEqualTo(InstalledPrice.Basis.GLOBAL_BAND);
        assertThat(p.perWatt().low()).isCloseTo(0.5 * 134, within(1e-9));
        assertThat(p.perWatt().high()).isCloseTo(1.0 * 134, within(1e-9));
    }

    @Test
    @DisplayName("Japan (high income, no example): the middle band; the United States: the expert's high example")
    void bands() {
        assertThat(InstalledPrice.rooftopPvPerWatt("JP", "JPY", T).perWatt().low()).isCloseTo(150, within(1e-9));
        assertThat(InstalledPrice.rooftopPvPerWatt("US", "USD", T).perWatt()).isEqualTo(Range.of(2.3, 3.6));
        assertThat(InstalledPrice.rooftopPvPerWatt("IN", "INR", T).perWatt()).isEqualTo(Range.of(40, 55));
    }

    @Test
    @DisplayName("no rate for the currency: US dollars, said so; unknown income: the low-to-middle band")
    void missing() {
        InstalledPrice.PerWatt p = InstalledPrice.rooftopPvPerWatt("VE", "VES", T);
        assertThat(p.inUsd()).isTrue();
        assertThat(p.currency()).isEqualTo("USD");
        assertThat(p.perWatt()).isEqualTo(Range.of(1.0, 2.0)); // upper-middle income
        InstalledPrice.PerWatt unknown = InstalledPrice.rooftopPvPerWatt("XX", "USD", T);
        assertThat(unknown.basis()).isEqualTo(InstalledPrice.Basis.GLOBAL_BAND_INCOME_UNKNOWN);
        assertThat(unknown.perWatt()).isEqualTo(Range.of(0.5, 2.0));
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
    @DisplayName("a home battery, installed: $300–600 a kWh in Romania (upper income), $200–300 in Kenya, R7,500–9,500 in South Africa")
    void battery() {
        InstalledPrice.PerWatt ro = InstalledPrice.batteryPerKwh("RO", "RON", T);
        assertThat(ro.perWatt().low()).isCloseTo(300 * 4.6, within(1e-9));
        assertThat(ro.perWatt().high()).isCloseTo(600 * 4.6, within(1e-9));
        assertThat(InstalledPrice.batteryPerKwh("KE", "KES", T).perWatt().low()).isCloseTo(200 * 134, within(1e-9));
        assertThat(InstalledPrice.batteryPerKwh("ZA", "ZAR", T).basis()).isEqualTo(InstalledPrice.Basis.REGIONAL);
    }
}
