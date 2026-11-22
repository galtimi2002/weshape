package com.weshape.backend.report;

import com.weshape.backend.calc.Co2;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPriceTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** docs/decisions/2026-11-22-last-pages.md. */
@DisplayName("The last pages: assumptions and sources, limitations, about, the red notice")
public class ClosingPagesTest {

    static final ReportFormat RO = new ReportFormat("RO", UnitSystem.METRIC, "RON");

    static ClosingPages pages(LocalDate started) {
        return new ClosingPages(RO, "RO", "RON", InstalledPriceTest.T, new ClosingPages.Dates(started,
                LocalDate.of(2026, 11, 22), LocalDate.of(2027, 10, 31), LocalDate.of(2026, 11, 23)));
    }

    @Test
    @DisplayName("assumptions: 20 years, not discounted, +3% a year, equipment prices; sources with their versions")
    void assumptions() {
        String t = SituationPageTest.text(pages(null).assumptions());
        assertThat(t).contains("Assumptions and sources", "Analysis horizon 20 years", "None: money is not discounted",
                "3% a year", "Equipment only, European shops, November 2026", "Not included",
                "PVGIS 5.3", "Global Wind Atlas 4.0", "ERA5", Co2.electricityVersion(), "World Bank, 2024 average",
                "expert parameters, version 2");
    }

    @Test
    @DisplayName("the red notice: answers given from–to, worked out on, the data, valid until, no responsibility after")
    void notice() {
        String t = SituationPageTest.text(pages(LocalDate.of(2026, 11, 18)).about("x.png"));
        assertThat(t).contains("Limitations and about WeShape Energy", "Disclaimer.", "About WeShape Energy",
                "How old is this report?", "Your answers were given from 18 November 2026 to 22 November 2026",
                "worked out on 23 November 2026", "valid until 31 October 2027",
                "WeShape Energy takes no responsibility for decisions made on this report after that date",
                "Coming soon on our website");
        String same = SituationPageTest.text(pages(null).about("x.png"));
        assertThat(same).contains("Your answers were given on 22 November 2026.");
    }
}
