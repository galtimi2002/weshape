package com.weshape.backend.assessment;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * The dates on a report (decided with Gál Timea, 2026-11-21).
 *
 * <p>A report is valid until the last day of the month before, a year on, whatever day of the month
 * it was made: made on 14 November 2026, valid until 31 October 2027; made on 1 March 2027, valid
 * until 29 February 2028.
 */
public final class ReportDates {

    /** How far the day the app sends may be from today in UTC: time zones reach from −12 h to +14 h. */
    private static final int DAYS_OFF_ALLOWED = 1;

    private ReportDates() {
    }

    public static LocalDate validUntil(LocalDate madeOn) {
        return madeOn.plusYears(1).withDayOfMonth(1).minusDays(1);
    }

    /**
     * The day the report is made: the person's own calendar day as the app sends it, if it is
     * within a day of today in UTC (their time zone); otherwise, or without one, today in UTC.
     */
    public static LocalDate madeOn(LocalDate sent, LocalDate todayUtc) {
        if (sent == null) return todayUtc;
        if (sent.isBefore(todayUtc.minusDays(DAYS_OFF_ALLOWED)) || sent.isAfter(todayUtc.plusDays(DAYS_OFF_ALLOWED))) {
            return todayUtc;
        }
        return sent;
    }

    /** How long before the report an assessment may have been started; older is taken as not known. */
    static final int MAX_DAYS_ANSWERING = 365;

    /**
     * The day the answers were started: as the app sends it when it is on or before the day the report is made
     * and within a year of it; otherwise, or without one, null (the report then gives only the day it was made).
     */
    public static LocalDate startedOn(LocalDate sent, LocalDate madeOn) {
        if (sent == null || sent.isAfter(madeOn) || sent.isBefore(madeOn.minusDays(MAX_DAYS_ANSWERING))) return null;
        return sent;
    }

    public static LocalDate todayUtc() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
