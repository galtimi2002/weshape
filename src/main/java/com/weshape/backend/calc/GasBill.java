package com.weshape.backend.calc;

import java.util.Locale;
import java.util.Map;

/**
 * Piped natural gas from the bill: the amount in the unit on the bill (m³, kWh, MJ, therm, CCF) turned
 * into kWh. Cubic metres need the gas's energy, which differs by country: kWh per m³ as read on the
 * meter (gross calorific value; where bills use normal m³, times the usual temperature/pressure
 * factor of about 0.95). Sources are given per country; "estimate" means no official figure was found
 * yet and the value must be checked. Full table: docs/decisions/2026-11-21-units-by-country.md.
 */
public final class GasBill {

    /** The unit of the gas on the bill (the app's choice). */
    public enum Unit { M3, KWH, MJ, THERM, CCF }

    /** kWh in a therm (100,000 BTU). */
    public static final double KWH_PER_THERM = 29.3071;
    /** m³ in a CCF (100 cubic feet). */
    public static final double M3_PER_CCF = 2.8316846592;

    /** Where no national figure is known: European H-gas [estimate]. */
    public static final Range DEFAULT_KWH_PER_M3 = new Range(10.0, 10.6, 11.4);

    /** kWh per m³, gross, by country (ISO 3166-1 alpha-2). */
    static final Map<String, Range> KWH_PER_M3 = Map.ofEntries(
            // MVM Next: 63,645 MJ "at least 1,729 m³" (≈ 36.8 MJ/m³) as the upper end; 34 MJ/m³, the
            // EU minimum for high-methane gas, as the lower end; typical = the middle.
            Map.entry("HU", new Range(9.44, 9.8, 10.2)),
            // Transgaz-measured PCS on bills "generally 10.5–11.5 kWh/m³" (alba24.ro, citing ANRE); typical = middle.
            Map.entry("RO", new Range(10.5, 11.0, 11.5)),
            // Bundesnetzagentur: Brennwert L-gas 8.4–11.2, H-gas 10–13.1 kWh/m³ (normal); × Zustandszahl ≈ 0.95.
            Map.entry("DE", new Range(8.0, 10.6, 12.4)),
            // Salzburg Netz sample bill 2024: 11.30–11.52 kWh/Nm³ (mean 11.38); × ≈ 0.95.
            Map.entry("AT", new Range(10.5, 10.8, 11.1)),
            // CBS: 31.65 MJ/m³ net → about 35.1 MJ/m³ gross (Groningen-quality L-gas).
            Map.entry("NL", new Range(9.5, 9.75, 10.0)),
            Map.entry("BE", new Range(9.5, 10.5, 11.5)), // estimate
            // Energie-Info (national energy ombudsman): 9–12.5 kWh/m³ by place and time; typical = middle.
            Map.entry("FR", new Range(9.0, 10.75, 12.5)),
            // ARERA: conventional PCS P = 0.038576 GJ/Smc = 10.72 kWh/Smc.
            Map.entry("IT", new Range(10.4, 10.7, 11.0)),
            // Tauron / PSG tariff: standard 39.5 MJ/m³ (10.97 kWh/m³), billing floor 38.0 MJ/m³; 34 MJ/m³ legal minimum.
            Map.entry("PL", new Range(9.44, 10.97, 11.2)),
            // ČEZ: 1 m³ ≈ 10.55 kWh.
            Map.entry("CZ", new Range(10.3, 10.55, 10.8)),
            Map.entry("SK", new Range(10.4, 10.6, 10.8)), // estimate
            // GOV.UK: CV 38–41 MJ/m³ (39.5 typical) × 1.02264 ÷ 3.6.
            Map.entry("GB", new Range(10.79, 11.22, 11.65)),
            Map.entry("IE", new Range(10.8, 11.1, 11.3)), // estimate (Gas Networks Ireland sets it per period)
            Map.entry("ES", new Range(11.0, 11.6, 12.0)), // estimate (Enagás publishes it per municipality)
            Map.entry("UA", new Range(9.2, 9.6, 10.0)), // estimate
            Map.entry("RS", new Range(9.2, 9.6, 10.0)), // estimate
            Map.entry("RU", new Range(9.2, 9.5, 10.0)), // estimate
            // EPDK communiqué: 9,155 kcal/m³ upper heating value = 10.64 kWh/m³.
            Map.entry("TR", new Range(10.4, 10.64, 10.9)),
            // EIA: heat content of gas consumed 1,037 Btu/ft³ (2024) = 10.73 kWh/m³.
            Map.entry("US", new Range(10.6, 10.73, 10.9))
    );

    private GasBill() {
    }

    /** The gas's energy per m³ in a country, kWh. */
    public static Range kwhPerM3(String country) {
        if (country == null) return DEFAULT_KWH_PER_M3;
        return KWH_PER_M3.getOrDefault(country.toUpperCase(Locale.ROOT), DEFAULT_KWH_PER_M3);
    }

    /** The amount on the bill in kWh. */
    public static Range kwh(double amount, Unit unit, String country) {
        if (!(amount >= 0)) throw new IllegalArgumentException("Gas cannot be negative");
        return switch (unit) {
            case KWH -> Range.exactly(amount);
            case MJ -> Range.exactly(amount / 3.6);
            case THERM -> Range.exactly(amount * KWH_PER_THERM);
            case M3 -> kwhPerM3(country).times(amount);
            case CCF -> kwhPerM3(country).times(amount * M3_PER_CCF);
        };
    }
}
