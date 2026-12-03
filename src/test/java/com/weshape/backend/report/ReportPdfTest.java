package com.weshape.backend.report;

import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.model.UnitSystem;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** The PDF itself: the numbers have to come out of it as they went in. */
@DisplayName("The report as PDF")
class ReportPdfTest {

    static Assessment sample() {
        Assessment a = new Assessment();
        a.setReportNumber("WSE-2026-11-00001");
        a.setStartedOn(LocalDate.of(2026, 11, 10));
        a.setMadeOn(LocalDate.of(2026, 11, 14));
        a.setValidUntil(LocalDate.of(2027, 10, 31));
        a.setLanguage("en");
        a.setCountry("RO");
        a.setUnitSystem(UnitSystem.METRIC);
        a.setCurrency("RON");
        a.setLatitude(46.7712);
        a.setLongitude(23.5897);
        a.setAddress("Strada X 29, Cluj-Napoca, Romania");
        return a;
    }

    static String text(byte[] pdf) throws IOException {
        try (PDDocument doc = PDDocument.load(pdf)) {
            // In the order seen on the page: the page counters are drawn after the words around them.
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(doc).replace(' ', ' ').replace(' ', ' ').replaceAll("\\s+", " ");
        }
    }

    @Test
    @DisplayName("the sample house: header, footer and page 2 with its figures, readable as text")
    void sampleHouse() throws IOException {
        String html = ReportService.html(sample(), SampleAnswers.answers(), BaselineTest.CLUJ,
                ResourcesTest.found(ResourcesTest.wind(4.1), null));
        byte[] pdf = ReportPdf.render(html);
        // Kept for a look: target/report-sample.pdf.
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "report-sample.pdf"), pdf);

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        int pages;
        try (PDDocument doc = PDDocument.load(pdf)) {
            pages = doc.getNumberOfPages();
            assertThat(pages).isGreaterThanOrEqualTo(3); // situation and resources, then rooftop solar
            assertThat(doc.getDocumentInformation().getTitle()).isEqualTo("WeShape Energy report WSE-2026-11-00001");
        }
        String t = text(pdf);
        assertThat(t).contains("WSE-2026-11-00001").doesNotContain("Energy report ·");
        assertThat(t).contains("Strada X 29, Cluj-Napoca, Romania");
        assertThat(t).contains("46.7712° N · 23.5897° E");
        assertThat(t).contains("Made: 14 November 2026");
        assertThat(t).contains("Valid until: 31 October 2027");
        assertThat(t).contains("Page 1 of " + pages).contains("Page " + pages + " of " + pages);
        assertThat(t).contains("Rooftop solar").contains("Your options on the roof");
        // Only ranked options get a page, numbered as in the ranked options table (Gál Timea, 2026-11-22).
        assertThat(t).contains("1., 2. and 3. Rooftop solar").doesNotContain("Wind, water, biogas and cooking");
        assertThat(t).contains("Resource data at the address").contains("1,220 kWh/kWp");
        assertThat(t).contains("Your situation and energy today");
        assertThat(t).contains("Back of the roof: there is a chimney");
        assertThat(t).contains("4,675 kWh").contains("6,313 RON");
        assertThat(t).contains("1,479 m³ ≈ 16,265 kWh").contains("4,959 RON");
        assertThat(t).contains("11,272 RON");
        assertThat(t).contains("1.22").contains("1.49").contains("0.274").contains("0.335");
    }

    @Test
    @DisplayName("an address with & and < is written safely")
    void oddAddress() throws IOException {
        Assessment a = sample();
        a.setAddress("Smith & Sons <Farm>, \"Old\" road");
        String t = text(ReportPdf.render(ReportService.html(a, SampleAnswers.answers(), null, null)));
        assertThat(t).contains("Smith & Sons <Farm>, \"Old\" road");
    }
}
