package com.weshape.backend.prices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds {@code src/main/resources/calc/countries.csv} ({@link CountryTable}) from the World Bank:
 * the official exchange rate (WDI PA.NUS.FCRF, local currency units per US dollar, period average; the
 * latest of the last seven years for each country) and the income group of each country.
 *
 * <p>In IntelliJ: right-click this file, Run 'CountryTableBuilder.main()'. It needs the internet and
 * takes a few seconds. It refuses to write a table that fails the checks, and says why. Then commit
 * the file.
 */
public final class CountryTableBuilder {

    static final String COUNTRIES = "https://api.worldbank.org/v2/country?format=json&per_page=500";
    static final String RATES = "https://api.worldbank.org/v2/country/all/indicator/PA.NUS.FCRF?format=json&per_page=20000&date=";

    private CountryTableBuilder() {
    }

    public static void main(String[] args) throws Exception {
        Path output = Path.of(args.length > 0 ? args[0] : "src/main/resources/" + CountryTable.RESOURCE);
        int lastYear = LocalDate.now().getYear() - 1;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        ObjectMapper mapper = new ObjectMapper();
        JsonNode countries = mapper.readTree(get(http, COUNTRIES)).get(1);
        JsonNode rates = mapper.readTree(get(http, RATES + (lastYear - 6) + ":" + lastYear)).get(1);
        String csv = build(countries, rates, LocalDate.now());
        CountryTable table = check(csv);
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, csv, StandardCharsets.UTF_8);
        System.out.println("Wrote " + output + ": " + table.size() + " countries, RON " + table.perUsd("RON").orElse(0.0)
                + ", EUR " + table.perUsd("EUR").orElse(0.0) + " per US$");
    }

    private static String get(HttpClient http, String url) throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException(url + ": HTTP " + r.statusCode());
        return r.body();
    }

    /** The table as CSV from the World Bank's two answers (country list, rates). */
    static String build(JsonNode countryList, JsonNode rateRows, LocalDate built) {
        // ISO3 → ISO2 and income, real countries only (not the aggregates).
        Map<String, String> iso2 = new HashMap<>();
        Map<String, String> income = new HashMap<>();
        for (JsonNode c : countryList) {
            if ("Aggregates".equals(c.path("region").path("value").asText())) continue;
            String two = c.path("iso2Code").asText();
            if (two.length() != 2) continue;
            iso2.put(c.path("id").asText(), two);
            income.put(two, c.path("incomeLevel").path("id").asText());
        }
        // The latest year with a value, for each country.
        Map<String, double[]> latest = new HashMap<>();
        for (JsonNode r : rateRows) {
            String two = iso2.get(r.path("countryiso3code").asText());
            if (two == null || r.path("value").isNull()) continue;
            int year = r.path("date").asInt();
            double v = r.path("value").asDouble();
            double[] have = latest.get(two);
            if (v > 0 && (have == null || year > have[1])) latest.put(two, new double[] {v, year});
        }
        StringBuilder b = new StringBuilder();
        b.append("# source: World Bank WDI PA.NUS.FCRF (official exchange rate, local currency per US$, period average, ")
                .append("latest year available); World Bank country income groups\n");
        b.append("# built: ").append(built).append('\n');
        b.append("country,currency,per_usd,year,income\n");
        for (Map.Entry<String, String> e : new TreeMap<>(income).entrySet()) {
            String code = e.getKey();
            Currency currency;
            try {
                currency = Currency.getInstance(Locale.of("", code));
            } catch (IllegalArgumentException ex) {
                currency = null;
            }
            if (currency == null) continue;
            double[] rate = latest.get(code);
            b.append(code).append(',').append(CURRENCY_NOW.getOrDefault(code, currency.getCurrencyCode())).append(',')
                    .append(rate == null ? "" : String.format(Locale.ROOT, "%.6g", rate[0])).append(',')
                    .append(rate == null ? "" : String.valueOf((int) rate[1])).append(',')
                    .append(e.getValue()).append('\n');
        }
        return b.toString();
    }

    /**
     * Currencies that changed after the Java runtime's list: Zimbabwe has used the ZiG (ZWG) since April 2024, and the
     * World Bank's rate is ZiG per dollar, while older Java still says ZWL (Gál Timea, 2026-12-03).
     */
    static final Map<String, String> CURRENCY_NOW = Map.of("ZW", "ZWG");

    /**
     * Refuses a table that is not plausible: too few countries, a dollar country not at 1, euro
     * countries that disagree, Romania or India far from what they have been.
     */
    static CountryTable check(String csv) {
        CountryTable t = CountryTable.parse(csv);
        List<String> problems = new ArrayList<>();
        if (t.size() < 180) problems.add("only " + t.size() + " countries");
        double ec = t.country("EC").map(CountryTable.Country::perUsd).orElse(0.0); // Ecuador uses the dollar
        if (Math.abs(ec - 1) > 0.01) problems.add("Ecuador (US$) at " + ec);
        List<Double> euro = new ArrayList<>();
        for (String c : List.of("DE", "FR", "IT", "ES", "NL", "AT", "FI", "IE", "PT", "BE")) {
            t.country(c).filter(x -> x.perUsd() > 0).ifPresent(x -> euro.add(x.perUsd()));
        }
        if (euro.size() < 5) problems.add("too few euro countries with a rate");
        else if (euro.stream().mapToDouble(d -> d).max().orElse(0) / euro.stream().mapToDouble(d -> d).min().orElse(1) > 1.02) {
            problems.add("euro countries disagree: " + euro);
        }
        double eur = t.perUsd("EUR").orElse(0.0);
        if (eur < 0.6 || eur > 1.4) problems.add("EUR at " + eur + " per US$");
        double ron = t.perUsd("RON").orElse(0.0);
        if (ron < 3 || ron > 7) problems.add("RON at " + ron + " per US$");
        double inr = t.perUsd("INR").orElse(0.0);
        if (inr < 50 || inr > 150) problems.add("INR at " + inr + " per US$");
        long withRate = 0;
        for (String c : List.of("RO", "HU", "DE", "US", "BR", "IN", "ZA", "NG", "KE", "CN", "JP", "AU")) {
            if (t.country(c).map(x -> x.perUsd() > 0 || c.equals("US")).orElse(false)) withRate++;
        }
        if (withRate < 12) problems.add("a main country has no rate");
        if (!problems.isEmpty()) throw new IllegalStateException("Country table refused: " + problems);
        return t;
    }
}
