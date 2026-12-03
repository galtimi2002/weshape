package com.weshape.backend.assessment;

import java.time.LocalDate;

/**
 * Report numbers: WSE-year-month-number, the number counting up within the month from 00001
 * (decided with Gál Timea, 2026-11-21), e.g. WSE-2026-11-00417. Five digits: up to 99,999 reports a month
 * (the highest so far is found by sorting the numbers as text, which needs them all the same length).
 */
public final class ReportNumbers {

    private ReportNumbers() {
    }

    /** "WSE-2026-11-" for any day in November 2026. */
    public static String prefix(LocalDate madeOn) {
        return String.format("WSE-%04d-%02d-", madeOn.getYear(), madeOn.getMonthValue());
    }

    /** The number after [last] (null: the first of the month). */
    public static String next(LocalDate madeOn, String last) {
        String prefix = prefix(madeOn);
        long n = 1;
        if (last != null && last.startsWith(prefix)) {
            n = Long.parseLong(last.substring(prefix.length())) + 1;
        }
        if (n > 99_999) throw new IllegalStateException("More than 99,999 reports in " + prefix);
        return prefix + String.format("%05d", n);
    }
}
