package com.weshape.backend.prices;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Exchange rates and income groups by country, from the World Bank (built by
 * {@link CountryTableBuilder}, decided with Gál Timea on 2026-11-22: docs/decisions/2026-11-22-rooftop-solar.md).
 *
 * <pre>
 * # source: World Bank WDI PA.NUS.FCRF (LCU per US$, period average); income groups ...
 * # built: 2026-11-22
 * country,currency,per_usd,year,income
 * RO,RON,4.5741,2024,HIC
 * </pre>
 * A currency used by several countries (the euro, the CFA francs) gets the middle of their rates.
 */
public final class CountryTable {

    public static final String RESOURCE = "calc/countries.csv";

    /** The World Bank's income groups. */
    public enum Income { LOW, LOWER_MIDDLE, UPPER_MIDDLE, HIGH, UNKNOWN }

    public record Country(String code, String currency, double perUsd, int year, Income income) {
    }

    private static volatile CountryTable bundled;

    private final Map<String, Country> countries;
    private final Map<String, Double> perUsd;
    private final Map<String, Integer> years;
    private final String built;

    private CountryTable(Map<String, Country> countries, String built) {
        this.countries = Map.copyOf(countries);
        this.built = built;
        Map<String, List<Country>> byCurrency = new HashMap<>();
        for (Country c : countries.values()) {
            if (c.perUsd() > 0) byCurrency.computeIfAbsent(c.currency(), k -> new ArrayList<>()).add(c);
        }
        Map<String, Double> rates = new HashMap<>();
        Map<String, Integer> yrs = new HashMap<>();
        byCurrency.forEach((currency, list) -> {
            List<Double> values = new ArrayList<>(list.stream().map(Country::perUsd).sorted().toList());
            rates.put(currency, values.get(values.size() / 2));
            yrs.put(currency, list.stream().mapToInt(Country::year).max().orElse(0));
        });
        rates.put("USD", 1.0);
        yrs.putIfAbsent("USD", yrs.values().stream().mapToInt(i -> i).max().orElse(0));
        this.perUsd = Map.copyOf(rates);
        this.years = Map.copyOf(yrs);
    }

    /** The copy shipped with the backend. */
    public static CountryTable bundled() {
        CountryTable t = bundled;
        if (t == null) {
            try (InputStream in = CountryTable.class.getClassLoader().getResourceAsStream(RESOURCE)) {
                if (in == null) throw new IllegalStateException("Missing " + RESOURCE + ": run CountryTableBuilder");
                t = parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            bundled = t;
        }
        return t;
    }

    public static CountryTable parse(String csv) {
        Map<String, Country> out = new HashMap<>();
        String built = "";
        boolean header = false;
        for (String raw : csv.split("\r?\n")) {
            String line = raw.strip();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                if (line.startsWith("# built:")) built = line.substring(8).strip();
                continue;
            }
            if (!header) {
                if (!line.equals("country,currency,per_usd,year,income")) {
                    throw new IllegalArgumentException("Unexpected header: " + line);
                }
                header = true;
                continue;
            }
            String[] f = line.split(",", -1);
            if (f.length != 5) throw new IllegalArgumentException("Bad line: " + line);
            double rate = f[2].isEmpty() ? 0 : Double.parseDouble(f[2]);
            int year = f[3].isEmpty() ? 0 : Integer.parseInt(f[3]);
            Income income = switch (f[4]) {
                case "LIC" -> Income.LOW;
                case "LMC" -> Income.LOWER_MIDDLE;
                case "UMC" -> Income.UPPER_MIDDLE;
                case "HIC" -> Income.HIGH;
                default -> Income.UNKNOWN;
            };
            if (!(rate >= 0)) throw new IllegalArgumentException("Bad rate: " + line);
            out.put(f[0].toUpperCase(Locale.ROOT), new Country(f[0].toUpperCase(Locale.ROOT), f[1], rate, year, income));
        }
        if (!header) throw new IllegalArgumentException("No header");
        return new CountryTable(out, built);
    }

    public Optional<Country> country(String code) {
        return Optional.ofNullable(code == null ? null : countries.get(code.toUpperCase(Locale.ROOT)));
    }

    public Income income(String country) {
        return country(country).map(Country::income).orElse(Income.UNKNOWN);
    }

    /** Units of the currency for one US dollar; empty when the table has no rate for it. */
    public Optional<Double> perUsd(String currency) {
        return Optional.ofNullable(currency == null ? null : perUsd.get(currency.toUpperCase(Locale.ROOT)));
    }

    /** The year of the rate used for the currency (0 when unknown). */
    public int year(String currency) {
        return currency == null ? 0 : years.getOrDefault(currency.toUpperCase(Locale.ROOT), 0);
    }

    public String built() {
        return built;
    }

    public int size() {
        return countries.size();
    }
}
