package com.weshape.backend.assessment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Report dates and numbers")
class ReportDatesTest {

    private static LocalDate d(int y, int m, int day) {
        return LocalDate.of(y, m, day);
    }

    @Test
    @DisplayName("valid until the last day of the month before, a year on, whatever the day it was made")
    void validUntil() {
        assertThat(ReportDates.validUntil(d(2026, 11, 14))).isEqualTo(d(2027, 10, 31));
        assertThat(ReportDates.validUntil(d(2026, 11, 1))).isEqualTo(d(2027, 10, 31));
        assertThat(ReportDates.validUntil(d(2026, 11, 30))).isEqualTo(d(2027, 10, 31));
        assertThat(ReportDates.validUntil(d(2027, 1, 20))).isEqualTo(d(2027, 12, 31));
        assertThat(ReportDates.validUntil(d(2027, 3, 1))).isEqualTo(d(2028, 2, 29)); // 2028 is a leap year
        assertThat(ReportDates.validUntil(d(2026, 3, 31))).isEqualTo(d(2027, 2, 28));
    }

    @Test
    @DisplayName("made on the person's own day, if within a day of today in UTC; otherwise today in UTC")
    void madeOn() {
        LocalDate today = d(2026, 11, 21);
        assertThat(ReportDates.madeOn(d(2026, 11, 22), today)).isEqualTo(d(2026, 11, 22)); // already tomorrow in Tokyo
        assertThat(ReportDates.madeOn(d(2026, 11, 20), today)).isEqualTo(d(2026, 11, 20)); // still yesterday in Hawaii
        assertThat(ReportDates.madeOn(d(2026, 11, 25), today)).isEqualTo(today);           // a wrong clock
        assertThat(ReportDates.madeOn(null, today)).isEqualTo(today);
    }

    @Test
    @DisplayName("started on: the person's day when on or before the report's day and within a year; otherwise not known")
    void startedOn() {
        LocalDate made = d(2026, 11, 22);
        assertThat(ReportDates.startedOn(d(2026, 11, 18), made)).isEqualTo(d(2026, 11, 18));
        assertThat(ReportDates.startedOn(made, made)).isEqualTo(made);
        assertThat(ReportDates.startedOn(d(2026, 11, 23), made)).isNull(); // after the report: a wrong clock
        assertThat(ReportDates.startedOn(d(2025, 11, 1), made)).isNull();  // more than a year before
        assertThat(ReportDates.startedOn(null, made)).isNull();
    }

    @Test
    @DisplayName("WSE-year-month-number, counting up within the month and starting again the next")
    void numbers() {
        assertThat(ReportNumbers.prefix(d(2026, 11, 14))).isEqualTo("WSE-2026-11-");
        assertThat(ReportNumbers.next(d(2026, 11, 14), null)).isEqualTo("WSE-2026-11-00001");
        assertThat(ReportNumbers.next(d(2026, 11, 14), "WSE-2026-11-00416")).isEqualTo("WSE-2026-11-00417");
        assertThat(ReportNumbers.next(d(2026, 12, 1), "WSE-2026-11-00417")).isEqualTo("WSE-2026-12-00001");
        assertThatThrownBy(() -> ReportNumbers.next(d(2026, 11, 14), "WSE-2026-11-99999"))
                .isInstanceOf(IllegalStateException.class);
    }
}
