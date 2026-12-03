package com.weshape.backend.prices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

@DisplayName("Exchange rates and income groups by country (World Bank)")
class CountryTableTest {

    static final String CSV = """
            # source: test
            # built: 2026-11-22
            country,currency,per_usd,year,income
            RO,RON,4.6,2024,HIC
            DE,EUR,0.92,2024,HIC
            FR,EUR,0.93,2024,HIC
            IT,EUR,0.94,2024,HIC
            KE,KES,134,2024,LMC
            VE,VES,,,UMC
            """;

    @Test
    @DisplayName("a rate per currency (the middle one where several countries share it), the income group, the year")
    void parse() {
        CountryTable t = CountryTable.parse(CSV);
        assertThat(t.size()).isEqualTo(6);
        assertThat(t.perUsd("RON")).contains(4.6);
        assertThat(t.perUsd("EUR")).contains(0.93);
        assertThat(t.perUsd("USD")).contains(1.0);
        assertThat(t.perUsd("VES")).isEmpty();
        assertThat(t.year("RON")).isEqualTo(2024);
        assertThat(t.income("KE")).isEqualTo(CountryTable.Income.LOWER_MIDDLE);
        assertThat(t.income("XX")).isEqualTo(CountryTable.Income.UNKNOWN);
        assertThat(t.built()).isEqualTo("2026-11-22");
    }

    @Test
    @DisplayName("a broken file is refused")
    void broken() {
        assertThatThrownBy(() -> CountryTable.parse("a,b\n")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CountryTable.parse("country,currency,per_usd,year,income\nRO,RON,-1,2024,HIC\n"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("built from the World Bank's answers: aggregates left out, the latest year kept, refused when not plausible")
    void build() throws Exception {
        ObjectMapper m = new ObjectMapper();
        JsonNode countries = m.readTree("""
                [{"id":"ROU","iso2Code":"RO","region":{"value":"Europe & Central Asia"},"incomeLevel":{"id":"HIC"}},
                 {"id":"EUU","iso2Code":"EU","region":{"value":"Aggregates"},"incomeLevel":{"id":"NA"}},
                 {"id":"KEN","iso2Code":"KE","region":{"value":"Sub-Saharan Africa"},"incomeLevel":{"id":"LMC"}}]
                """);
        JsonNode rates = m.readTree("""
                [{"countryiso3code":"ROU","date":"2024","value":4.57},
                 {"countryiso3code":"ROU","date":"2023","value":4.57},
                 {"countryiso3code":"ROU","date":"2025","value":null},
                 {"countryiso3code":"EUU","date":"2024","value":0.92},
                 {"countryiso3code":"KEN","date":"2023","value":139.8}]
                """);
        String csv = CountryTableBuilder.build(countries, rates, LocalDate.of(2026, 11, 22));
        CountryTable t = CountryTable.parse(csv);
        assertThat(t.size()).isEqualTo(2);
        assertThat(t.perUsd("RON").orElseThrow()).isCloseTo(4.57, within(1e-9));
        assertThat(t.year("RON")).isEqualTo(2024);
        assertThat(t.year("KES")).isEqualTo(2023);
        // Two countries are far too few for the real table.
        assertThatThrownBy(() -> CountryTableBuilder.check(csv)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only 2 countries");
    }

    @Test
    @DisplayName("the table shipped with the backend passes the same checks")
    void bundled() {
        CountryTable t = CountryTable.bundled();
        assertThat(t.size()).isGreaterThanOrEqualTo(180);
        assertThat(t.perUsd("EUR").orElseThrow()).isBetween(0.6, 1.4);
        assertThat(t.income("RO")).isEqualTo(CountryTable.Income.HIGH);
    }

    @Test
    @DisplayName("Zimbabwe's rate is under the ZiG (ZWG), the currency the World Bank's rate is in, not the old ZWL")
    void zimbabwe() {
        CountryTable t = CountryTable.bundled();
        assertThat(t.perUsd("ZWG").orElseThrow()).isBetween(10.0, 100.0);
        assertThat(t.perUsd("ZWL")).isEmpty();
        assertThat(CountryTableBuilder.CURRENCY_NOW).containsEntry("ZW", "ZWG");
    }
}
