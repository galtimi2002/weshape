package com.weshape.backend.prices;

import com.weshape.backend.calc.Range;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Installed prices (equipment and installation, taxes included, before incentives), from the expert's
 * cost bands (expert input v2, section 11), decided with Timi on 2026-11-22
 * (docs/decisions/2026-11-22-rooftop-solar.md):
 *
 * <ul>
 *   <li>where the expert gave a regional example, that example, in its own currency;</li>
 *   <li>elsewhere the expert's global band by the country's World Bank income group: low and
 *       lower-middle income the low band, every other country the middle band (the European examples
 *       fall in the middle band too);</li>
 *   <li>converted with the World Bank exchange rates ({@link CountryTable}); a currency without a rate
 *       stays in US dollars, and says so.</li>
 * </ul>
 * The bands are for a typical home system of about 5 kWp; {@link #rooftopPv} spreads a fixed part over a
 * smaller system [Judgement, WeShape: 30% fixed].
 */
public final class InstalledPrice {

    /** The size the expert's bands are for, kWp. */
    public static final double TYPICAL_KWP = 5;
    /** Share of a typical system's price that does not shrink with its size [Judgement, WeShape]. */
    public static final double FIXED_SHARE = 0.30;

    /** Where a price comes from: shown in the report. */
    public enum Basis { REGIONAL, GLOBAL_BAND, GLOBAL_BAND_INCOME_UNKNOWN }

    /**
     * A price per watt in the person's currency (or US dollars when there is no rate for it).
     *
     * @param region   the expert's region or band, for the report ("Central and Eastern Europe")
     * @param currency the currency of {@code perWatt}
     */
    public record PerWatt(Range perWatt, String currency, Basis basis, String region, boolean inUsd) {
    }

    static final Set<String> CENTRAL_EASTERN_EUROPE = Set.of("BG", "CZ", "EE", "HR", "HU", "LT", "LV", "PL", "RO", "SI",
            "SK", "RS", "BA", "ME", "MK", "AL", "XK", "MD", "UA");
    static final Set<String> WESTERN_EUROPE = Set.of("AT", "BE", "CH", "DE", "DK", "ES", "FI", "FR", "GB", "GR", "IE",
            "IS", "IT", "LU", "MT", "NL", "NO", "PT", "SE", "CY", "LI", "MC", "AD", "SM");

    private record Band(Range perWatt, String currency, String region) {
    }

    /** In the expert's "Central and Eastern Europe". */
    public static boolean isCentralEasternEurope(String country) {
        return country != null && CENTRAL_EASTERN_EUROPE.contains(country.toUpperCase(Locale.ROOT));
    }

    /** In the expert's "Western Europe". */
    public static boolean isWesternEurope(String country) {
        return country != null && WESTERN_EUROPE.contains(country.toUpperCase(Locale.ROOT));
    }

    private InstalledPrice() {
    }

    /** The expert's rooftop PV band for the country, per watt, in its own currency. */
    static Band rooftopBand(String country, CountryTable.Income income) {
        String c = country == null ? "" : country.toUpperCase(Locale.ROOT);
        if (CENTRAL_EASTERN_EUROPE.contains(c)) return new Band(Range.of(0.80, 1.20), "EUR", "Central and Eastern Europe");
        if (WESTERN_EUROPE.contains(c)) return new Band(Range.of(1.20, 1.80), "EUR", "Western Europe");
        return switch (c) {
            // A 5 kWp system R$13,000–25,000 [S33].
            case "BR" -> new Band(Range.of(2.6, 5.0), "BRL", "Brazil");
            case "AU" -> new Band(Range.of(0.6, 0.9), "USD", "Australia");
            case "IN" -> new Band(Range.of(40, 55), "INR", "India");
            // A grid-tied 5 kW system R85,000–120,000.
            case "ZA" -> new Band(Range.of(17, 24), "ZAR", "South Africa");
            case "US" -> new Band(Range.of(2.3, 3.6), "USD", "United States");
            default -> switch (income) {
                case LOW, LOWER_MIDDLE -> new Band(Range.of(0.5, 1.0), "USD", "global band, low");
                case UPPER_MIDDLE, HIGH -> new Band(Range.of(1.0, 2.0), "USD", "global band, medium");
                case UNKNOWN -> new Band(Range.of(0.5, 2.0), "USD", "global band, low to medium");
            };
        };
    }

    /** Rooftop PV, installed, per watt, in {@code currency}. */
    public static PerWatt rooftopPvPerWatt(String country, String currency, CountryTable table) {
        CountryTable.Income income = table.income(country);
        Band band = rooftopBand(country, income);
        boolean regional = !band.region().startsWith("global");
        Basis basis = regional ? Basis.REGIONAL
                : income == CountryTable.Income.UNKNOWN ? Basis.GLOBAL_BAND_INCOME_UNKNOWN : Basis.GLOBAL_BAND;
        Optional<Range> converted = convert(band.perWatt(), band.currency(), currency, table);
        if (converted.isPresent()) return new PerWatt(converted.get(), currency, basis, band.region(), false);
        Range usd = convert(band.perWatt(), band.currency(), "USD", table).orElse(band.perWatt());
        return new PerWatt(usd, "USD", basis, band.region(), true);
    }

    /**
     * A home battery, installed, per kWh of capacity, in {@code currency} (decided with Timi, 2026-11-22,
     * docs/decisions/2026-11-22-battery.md): South Africa the expert's example (about R8,500/kWh, taken as
     * R7,500–9,500); elsewhere the expert's band by income group: low and lower-middle income $200–300
     * ("under $300", from $200 [Judgement]), every other country $300–600; income not known $200–600.
     * Returned in the same record as a per-watt price, the amount being per kWh.
     */
    public static PerWatt batteryPerKwh(String country, String currency, CountryTable table) {
        CountryTable.Income income = table.income(country);
        Band band;
        if ("ZA".equalsIgnoreCase(country)) {
            band = new Band(Range.of(7500, 9500), "ZAR", "South Africa");
        } else {
            band = switch (income) {
                case LOW, LOWER_MIDDLE -> new Band(Range.of(200, 300), "USD", "global band, low");
                case UPPER_MIDDLE, HIGH -> new Band(Range.of(300, 600), "USD", "global band, medium");
                case UNKNOWN -> new Band(Range.of(200, 600), "USD", "global band, low to medium");
            };
        }
        boolean regional = !band.region().startsWith("global");
        Basis basis = regional ? Basis.REGIONAL
                : income == CountryTable.Income.UNKNOWN ? Basis.GLOBAL_BAND_INCOME_UNKNOWN : Basis.GLOBAL_BAND;
        Optional<Range> converted = convert(band.perWatt(), band.currency(), currency, table);
        if (converted.isPresent()) return new PerWatt(converted.get(), currency, basis, band.region(), false);
        Range usd = convert(band.perWatt(), band.currency(), "USD", table).orElse(band.perWatt());
        return new PerWatt(usd, "USD", basis, band.region(), true);
    }

    /** The installed price of a rooftop system of {@code kWp}: a fixed part and a part per kWp. */
    public static Range rooftopPv(PerWatt perWatt, double kWp) {
        double factor = FIXED_SHARE + (1 - FIXED_SHARE) * kWp / TYPICAL_KWP;
        return perWatt.perWatt().times(TYPICAL_KWP * 1000 * factor);
    }

    /** An amount from one currency to another through the US dollar; empty when a rate is missing. */
    public static Optional<Range> convert(Range amount, String from, String to, CountryTable table) {
        if (from.equalsIgnoreCase(to)) return Optional.of(amount);
        Optional<Double> fromPerUsd = table.perUsd(from);
        Optional<Double> toPerUsd = table.perUsd(to);
        if (fromPerUsd.isEmpty() || toPerUsd.isEmpty() || fromPerUsd.get() <= 0) return Optional.empty();
        return Optional.of(amount.times(toPerUsd.get() / fromPerUsd.get()));
    }
}
