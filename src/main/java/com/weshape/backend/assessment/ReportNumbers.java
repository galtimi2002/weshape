package com.weshape.backend.assessment;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Report numbers: WSE-year-month-day-hour-minute-second-NNNNN-initials-country-tier
 * (decided with Gál Timea, 2026-12-06), e.g. WSE-2026-12-06-13-10-45-00001-GT-RO-PREMIUM.
 * <ul>
 *   <li>the date and time: the person's own wall-clock time when sending;</li>
 *   <li>NNNNN: counts from 00001 each day (up to 99,999 a day);</li>
 *   <li>initials: the first letter of the last name, then of the first name (Gál Timea: GT),
 *       without accents; X for a missing or non-Latin name;</li>
 *   <li>country: ISO 3166-1 alpha-2 of the place assessed (RO, HU, DE);</li>
 *   <li>tier: FREE, or PREMIUM for every paid type (PREMIUM1, PREMIUM2, PREMIUM3).</li>
 * </ul>
 */
public final class ReportNumbers {

    static final int MAX_PER_DAY = 99_999;

    private ReportNumbers() {
    }

    public static String of(LocalDateTime madeAt, int dayNumber, String initials, String country, ReportTier tier) {
        if (dayNumber < 1 || dayNumber > MAX_PER_DAY) {
            throw new IllegalStateException("Report number of the day out of range: " + dayNumber);
        }
        return String.format(Locale.ROOT, "WSE-%04d-%02d-%02d-%02d-%02d-%02d-%05d-%s-%s-%s",
                madeAt.getYear(), madeAt.getMonthValue(), madeAt.getDayOfMonth(),
                madeAt.getHour(), madeAt.getMinute(), madeAt.getSecond(),
                dayNumber, initials, country.toUpperCase(Locale.ROOT), tier.numberSuffix());
    }

    /** Last name first, as in Hungarian: Gál Timea (last "Gál", first "Timea") gives GT. */
    public static String initials(String lastName, String firstName) {
        return initial(lastName) + initial(firstName);
    }

    private static String initial(String name) {
        if (name == null) return "X";
        String plain = Normalizer.normalize(name.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        for (int i = 0; i < plain.length(); i++) {
            char c = Character.toUpperCase(plain.charAt(i));
            if (c >= 'A' && c <= 'Z') return String.valueOf(c);
            if (Character.isLetter(c)) return "X"; // a name in another script
        }
        return "X";
    }
}
