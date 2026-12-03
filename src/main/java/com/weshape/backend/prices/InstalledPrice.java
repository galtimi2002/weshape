package com.weshape.backend.prices;

import com.weshape.backend.calc.Range;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Equipment prices (the equipment with its mounting and cables, taxes included, before grants; no
 * installation work), decided with Gál Timea on 2026-11-22 (docs/decisions/2026-11-22-equipment-prices.md):
 * European shop prices, November 2026 (docs/research/equipment-prices.md), converted with the World Bank
 * exchange rates ({@link CountryTable}) for every country; a currency without a rate stays in euros converted
 * to US dollars, and says so. Installation is not included: quotes from partner installers come later.
 *
 * <p>The class keeps its old name; {@link #convert} and the regional sets are used by every option.
 * {@link #rooftopPv} spreads a fixed part (the inverter, cables) over a smaller system [Judgement, WeShape:
 * 30% fixed].
 */
public final class InstalledPrice {

    /** Where the equipment prices come from, for the report. */
    public static final String EUROPEAN_SHOPS = "European shops";

    /** The size the prices per kWp are for, kWp. */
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

    /**
     * Rooftop PV equipment per watt (panels, inverter, mounting, cables), the same for every country: European shops,
     * November 2026, €450–900 per kWp (docs/research/equipment-prices.md: E1, E2). Installation is not included
     * (Gál Timea, 2026-11-22: quotes from partner installers come later).
     */
    static Band rooftopBand(String country, CountryTable.Income income) {
        return new Band(Range.of(0.45, 0.90), "EUR", EUROPEAN_SHOPS);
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
     * A home battery, installed, per kWh of capacity, in {@code currency} (decided with Gál Timea, 2026-11-22,
     * docs/decisions/2026-11-22-battery.md): South Africa the expert's example (about R8,500/kWh, taken as
     * R7,500–9,500); elsewhere the expert's band by income group: low and lower-middle income $200–300
     * ("under $300", from $200 [Judgement]), every other country $300–600; income not known $200–600.
     * Returned in the same record as a per-watt price, the amount being per kWh.
     */
    public static PerWatt batteryPerKwh(String country, String currency, CountryTable table) {
        CountryTable.Income income = table.income(country);
        // Home batteries in European shops, €150–500 per kWh (E4, E5), for every country.
        Band band = new Band(Range.of(150, 500), "EUR", EUROPEAN_SHOPS);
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
