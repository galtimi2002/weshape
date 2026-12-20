package com.weshape.backend.report;

import com.weshape.backend.model.UnitSystem;

import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Arrays;
import java.util.Currency;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Numbers, dates, money and measures in the report, as people write them in the person's country.
 * The report is in English for now, so the formats are English as written in that country where
 * Java (CLDR) knows them ("en-DE": 1.234,5; "en-US": November 22, 2026), and international English
 * otherwise ("en-001": 22 November 2026, 1,234.5). The measures are the ones the assessment was
 * answered in (metric or US), fixed when it was sent.
 */
public final class ReportFormat {

    public static final double SQ_FT_PER_M2 = 1 / (0.3048 * 0.3048);
    public static final double FEET_PER_M = 1 / 0.3048;
    public static final double INCHES_PER_CM = 1 / 2.54;

    private static final Set<Locale> KNOWN = new HashSet<>(Arrays.asList(NumberFormat.getAvailableLocales()));
    private static final Locale INTERNATIONAL = Locale.forLanguageTag("en-001");
    /** A space that keeps a number with its unit. */
    static final String NBSP = " ";

    private final Locale locale;
    private final boolean us;
    private final Currency currency;
    private final String country;

    public ReportFormat(String country, UnitSystem units, String currencyCode) {
        this.country = country == null ? "" : country.toUpperCase(Locale.ROOT);
        Locale inCountry = new Locale.Builder().setLanguage("en").setRegion(country).build();
        this.locale = KNOWN.contains(inCountry) ? inCountry : INTERNATIONAL;
        this.us = units == UnitSystem.US;
        this.currency = Currency.getInstance(currencyCode);
    }

    /** The person's country (ISO code). */
    public String country() {
        return country;
    }

    public Locale locale() {
        return locale;
    }

    public boolean us() {
        return us;
    }

    // ------------------------------------------------------------------ numbers and dates

    /** A number with this many decimals, grouped: "4,675", "21.6". */
    public String number(double v, int decimals) {
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setRoundingMode(RoundingMode.HALF_UP);
        f.setMinimumFractionDigits(decimals);
        f.setMaximumFractionDigits(decimals);
        String s = f.format(v);
        // "−0" reads as a sign error.
        return s.matches("-0([.,]0+)?") ? s.substring(1) : s;
    }

    /**
     * Payback years on page 1: one decimal, dropped when it is 0 ("4", "4.5"; KAN-350, Gál Timea, 2026-12-20).
     */
    public String years(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setRoundingMode(RoundingMode.HALF_UP);
        f.setMinimumFractionDigits(0);
        f.setMaximumFractionDigits(1);
        String s = f.format(v);
        return s.matches("-0([.,]0+)?") ? s.substring(1) : s;
    }

    /** A whole number: "4,675". */
    public String whole(double v) {
        return number(v, 0);
    }

    /** Three significant digits, for prices per kWh: "1.35", "0.305", "70.4". */
    public String significant(double v) {
        if (v == 0) return number(0, 0);
        int decimals = Math.max(0, 2 - (int) Math.floor(Math.log10(Math.abs(v))));
        return number(v, Math.min(decimals, 4));
    }

    /** "22 November 2026", or "November 22, 2026" in the United States. */
    public String date(LocalDate d) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(d);
    }

    /** "46.7712° N · 23.5897° E". */
    public String coordinates(double lat, double lon) {
        return number(Math.abs(lat), 4) + "°" + NBSP + (lat < 0 ? "S" : "N") + " · "
                + number(Math.abs(lon), 4) + "°" + NBSP + (lon < 0 ? "W" : "E");
    }

    // ------------------------------------------------------------------ money

    /** An amount of money, whole: "6,313 RON", "$6,313", "6.313 €". */
    public String money(double v) {
        return money(v, 0);
    }

    /** A sum rounded to three significant digits, for estimates: 9,736 → 9,740; 14,605 → 14,600. */
    public static double rounded(double v) {
        if (v == 0) return 0;
        double step = Math.pow(10, Math.floor(Math.log10(Math.abs(v))) - 2);
        return Math.round(v / step) * step;
    }

    /** A range of money, three significant digits: "9,740–14,600 RON", "$9,740–$14,600". */
    public String moneyRange(double low, double high) {
        String symbol = currencySymbol();
        if (symbol.chars().allMatch(Character::isLetter)) {
            return whole(rounded(low)) + "–" + whole(rounded(high)) + NBSP + symbol;
        }
        return money(rounded(low)) + "–" + money(rounded(high));
    }

    /** Money with a price's digits: "1.35 RON", "$0.152". */
    public String price(double v) {
        if (v == 0) return money(0, 0);
        int decimals = Math.max(0, 2 - (int) Math.floor(Math.log10(Math.abs(v))));
        return money(v, Math.min(decimals, 4));
    }

    /** A price of one bag, bottle or m³: whole when it is whole or large, else with cents: "25 €", "3.35 RON". */
    public String unitPrice(double v) {
        return money(v, Math.abs(v - Math.rint(v)) < 0.005 || Math.abs(v) >= 100 ? 0 : 2);
    }

    /** The ISO code of the currency: "RON". */
    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    /** The currency as written after a number or in a heading: "RON", "$", "€". */
    public String currencySymbol() {
        return currency.getSymbol(locale);
    }

    private String money(double v, int decimals) {
        String symbol = currencySymbol();
        // A code or a word ("RON", "kr") goes after the number with a space; Java would glue it in front.
        if (symbol.chars().allMatch(Character::isLetter)) return number(v, decimals) + NBSP + symbol;
        NumberFormat f = NumberFormat.getCurrencyInstance(locale);
        f.setCurrency(currency);
        f.setRoundingMode(RoundingMode.HALF_UP);
        f.setMinimumFractionDigits(decimals);
        f.setMaximumFractionDigits(decimals);
        return f.format(v);
    }

    // ------------------------------------------------------------------ measures

    /** A floor or roof area given in m²: "120 m²", or "1,290 sq ft" in US units. */
    public String area(double m2) {
        if (us) return whole(roundNicely(m2 * SQ_FT_PER_M2)) + NBSP + "sq" + NBSP + "ft";
        return whole(m2) + NBSP + "m²";
    }

    /** A length given in metres, one decimal: "1.2 m", "3.9 ft". */
    public String length(double m) {
        return us ? number(m * FEET_PER_M, 1) + NBSP + "ft" : number(m, 1) + NBSP + "m";
    }

    /** A length given in cm, as the app rounds it on its buttons: "5 cm", "2 in". */
    public String smallLength(double cm) {
        return us ? whole(Math.round(cm * INCHES_PER_CM)) + NBSP + "in" : whole(cm) + NBSP + "cm";
    }

    /** Width × height given in metres: "1.2 × 1.0 m", "3.9 × 3.3 ft". */
    public String widthByHeight(double wM, double hM) {
        double k = us ? FEET_PER_M : 1;
        return number(wM * k, 1) + " × " + number(hM * k, 1) + NBSP + (us ? "ft" : "m");
    }

    /** A wind speed, one decimal: "4.1 m/s", "9.2 mph". */
    public String speed(double ms) {
        return us ? number(ms * 3600 / 1609.344, 1) + NBSP + "mph" : number(ms, 1) + NBSP + "m/s";
    }

    /** A distance given in km: metres under 1 km, one decimal under 10, whole from there; "300 m", "2 km", "1.2 mi". */
    public String distance(double km) {
        if (!us && km < 1) return whole(Math.max(10, Math.round(km * 100) * 10)) + NBSP + "m";
        double v = us ? km / 1.609344 : km;
        String n = Math.abs(v - Math.rint(v)) < 0.05 || v >= 10 ? whole(v) : number(v, 1);
        return n + NBSP + (us ? "mi" : "km");
    }

    /** A river flow given in m³/s: litres a second under 1 m³/s, else three digits: "400 L/s", "12.4 m³/s", "14.1 cfs". */
    public String flow(double m3s) {
        if (us) return significant(m3s * 35.3146667) + NBSP + "cfs";
        return m3s < 1 ? whole(m3s * 1000) + NBSP + "L/s" : significant(m3s) + NBSP + "m³/s";
    }

    /** A volume of water given in litres, whole: "450 L", "119 gal" (US gallons). */
    public String litres(double l) {
        return us ? whole(Math.round(l / 3.785411784)) + NBSP + "gal" : whole(Math.round(l)) + NBSP + "L";
    }

    /** A temperature given in °C, one decimal: "10.5 °C", "50.9 °F". */
    public String temperature(double c) {
        return us ? number(c * 1.8 + 32, 1) + NBSP + "°F" : number(c, 1) + NBSP + "°C";
    }

    /** A mass given in kg, whole: "1,173 kg", "2,586 lb". */
    public String mass(double kg) {
        return us ? whole(kg / 0.45359237) + NBSP + "lb" : whole(kg) + NBSP + "kg";
    }

    /** "5–10 cm", "2–4 in". */
    public String smallLengths(double fromCm, double toCm) {
        if (!us) return whole(fromCm) + "–" + whole(toCm) + NBSP + "cm";
        return whole(Math.round(fromCm * INCHES_PER_CM)) + "–" + whole(Math.round(toCm * INCHES_PER_CM)) + NBSP + "in";
    }

    /** "1–2 m", "3–7 ft". */
    public String lengths(double fromM, double toM) {
        if (!us) return whole(fromM) + "–" + whole(toM) + NBSP + "m";
        return whole(Math.round(fromM * FEET_PER_M)) + "–" + whole(Math.round(toM * FEET_PER_M)) + NBSP + "ft";
    }

    /** "3 m", "10 ft". */
    public String roundLength(double m) {
        return us ? whole(Math.round(m * FEET_PER_M)) + NBSP + "ft" : whole(m) + NBSP + "m";
    }

    /** Two significant digits from 10 up, as a converted size is said: 646 → 650, 1,292 → 1,300. */
    static double roundNicely(double v) {
        if (v < 10) return Math.round(v);
        double step = Math.pow(10, Math.floor(Math.log10(v)) - 1);
        return Math.round(v / step) * step;
    }

    // ------------------------------------------------------------------ XHTML

    /** Text for XHTML: & < > " escaped. */
    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                default -> {
                    // Control characters are not allowed in XML.
                    if (c >= 0x20 || c == '\n' || c == '\t') b.append(c);
                }
            }
        }
        return b.toString();
    }
}
