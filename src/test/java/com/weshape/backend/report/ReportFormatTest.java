package com.weshape.backend.report;

import com.weshape.backend.model.UnitSystem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Numbers, dates, money and measures in the report")
class ReportFormatTest {

    private static String plain(String s) {
        return s.replace(' ', ' ').replace(' ', ' ');
    }

    @Test
    @DisplayName("KAN-350: page 1 payback years with one decimal, dropped when it is 0")
    void years() {
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        assertThat(f.years(4.0)).isEqualTo("4");
        assertThat(f.years(4.04)).isEqualTo("4");
        assertThat(f.years(4.5)).isEqualTo("4.5");
        assertThat(f.years(1.94)).isEqualTo("1.9");
    }

    @Test
    @DisplayName("Romania: international English, day first; RON after the number")
    void romania() {
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        assertThat(f.whole(4674.7)).isEqualTo("4,675");
        assertThat(f.number(21.63, 1)).isEqualTo("21.6");
        assertThat(f.number(0.25, 1)).isEqualTo("0.3"); // half up, not to even
        assertThat(f.date(LocalDate.of(2026, 11, 22))).isEqualTo("22 November 2026");
        assertThat(plain(f.money(6312.9))).isEqualTo("6,313 RON");
        assertThat(plain(f.price(1580.0 / 1170))).isEqualTo("1.35 RON");
        assertThat(plain(f.price(2180.0 / 650 / 11))).isEqualTo("0.305 RON");
        assertThat(plain(f.unitPrice(25))).isEqualTo("25 RON");
        assertThat(plain(f.unitPrice(2180.0 / 650))).isEqualTo("3.35 RON");
        assertThat(plain(f.area(120))).isEqualTo("120 m²");
        assertThat(plain(f.smallLength(5))).isEqualTo("5 cm");
        assertThat(plain(f.widthByHeight(1.2, 1))).isEqualTo("1.2 × 1.0 m");
        assertThat(plain(f.coordinates(46.7712, 23.5897))).isEqualTo("46.7712° N · 23.5897° E");
        assertThat(plain(f.coordinates(-33.9, -70.6))).isEqualTo("33.9000° S · 70.6000° W");
    }

    @Test
    @DisplayName("the United States: month first, the dollar in front, square feet, inches, pounds")
    void unitedStates() {
        ReportFormat f = new ReportFormat("US", UnitSystem.US, "USD");
        assertThat(f.date(LocalDate.of(2027, 10, 31))).isEqualTo("October 31, 2027");
        assertThat(f.money(6312.9)).isEqualTo("$6,313");
        assertThat(f.price(0.152)).isEqualTo("$0.152");
        assertThat(plain(f.area(120))).isEqualTo("1,300 sq ft"); // 1,292 rounded as the app does
        assertThat(plain(f.area(60))).isEqualTo("650 sq ft");
        assertThat(plain(f.smallLength(5))).isEqualTo("2 in");
        assertThat(plain(f.smallLengths(5, 10))).isEqualTo("2–4 in");
        assertThat(plain(f.mass(1000))).isEqualTo("2,205 lb");
    }

    @Test
    @DisplayName("Germany: English with the German separators and the euro after")
    void germany() {
        ReportFormat f = new ReportFormat("DE", UnitSystem.METRIC, "EUR");
        assertThat(f.number(1234.5, 1)).isEqualTo("1.234,5");
        assertThat(plain(f.money(6312.9))).contains("6.313").contains("€");
        assertThat(f.date(LocalDate.of(2026, 11, 22))).isEqualTo("22 November 2026");
    }

    @Test
    @DisplayName("three significant digits for prices; no minus zero")
    void significant() {
        ReportFormat f = new ReportFormat("GB", UnitSystem.METRIC, "GBP");
        assertThat(f.significant(1.35043)).isEqualTo("1.35");
        assertThat(f.significant(0.30489)).isEqualTo("0.305");
        assertThat(f.significant(70.43)).isEqualTo("70.4");
        assertThat(f.significant(1234.5)).isEqualTo("1,235");
        assertThat(f.whole(-0.2)).isEqualTo("0");
    }

    @Test
    @DisplayName("text for XHTML is escaped, control characters dropped")
    void escape() {
        assertThat(ReportFormat.esc("A & B <c> \"d\"\u0007")).isEqualTo("A &amp; B &lt;c&gt; &quot;d&quot;");
        assertThat(ReportFormat.esc(null)).isEmpty();
    }
}
