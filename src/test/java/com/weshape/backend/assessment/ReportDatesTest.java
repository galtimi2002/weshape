package com.weshape.backend.assessment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
    @DisplayName("WSE-date-time-NNNNN-initials-country-tier")
    void numbers() {
        LocalDateTime at = LocalDateTime.of(2026, 12, 6, 13, 10, 45);
        assertThat(ReportNumbers.of(at, 1, "GT", "ro", ReportTier.PREMIUM2))
                .isEqualTo("WSE-2026-12-06-13-10-45-00001-GT-RO-PREMIUM");
        assertThat(ReportNumbers.of(LocalDateTime.of(2027, 1, 2, 3, 4, 5), 417, "XX", "DE", ReportTier.FREE))
                .isEqualTo("WSE-2027-01-02-03-04-05-00417-XX-DE-FREE");
        assertThatThrownBy(() -> ReportNumbers.of(at, 100_000, "GT", "RO", ReportTier.PREMIUM2))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("initials: last name first, without accents; X for a missing or non-Latin name")
    void initials() {
        assertThat(ReportNumbers.initials("Gál", "Timea")).isEqualTo("GT");
        assertThat(ReportNumbers.initials("Ábrahám", "Éva")).isEqualTo("AE");
        assertThat(ReportNumbers.initials(" Ştefan", "ion")).isEqualTo("SI");
        assertThat(ReportNumbers.initials(null, "Timea")).isEqualTo("XT");
        assertThat(ReportNumbers.initials("", "  ")).isEqualTo("XX");
        assertThat(ReportNumbers.initials("王", "Ana")).isEqualTo("XA");
    }
}
