package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.Ranking.Left;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** docs/decisions/2026-11-22-summary.md, on the Cluj sample house. */
@DisplayName("Page 1, the summary")
class SummaryPageTest {

    static final ReportFormat RO = new ReportFormat("RO", UnitSystem.METRIC, "RON");

    static SummaryPage page(ObjectNode a, double[] climate, Resources.Found found) {
        Assessment s = ReportPdfTest.sample();
        Baseline.Result base = Baseline.of(a, "RO", climate);
        var roof = found == null ? null : ReportService.rooftopResult(s, a, RO, base, found.solar());
        var balcony = found == null ? null : ReportService.balconyResult(s, a, base, found.upright());
        var water = found == null ? null : SolarWaterHeater.of(a, "RO", "RON", base, found.solar().pvout(), InstalledPriceTest.T);
        var heat = HeatPumpOption.of(a, "RO", "RON", base, climate, InstalledPriceTest.T);
        var boilers = BoilerOption.of(a, "RO", "RON", base, climate, InstalledPriceTest.T);
        var other = OtherOptions.of(a, "RO", "RON", base, climate, found, InstalledPriceTest.T);
        Ranking.Options o = new Ranking.Options(roof, balcony, water, heat, boilers, other);
        Ranking.Result r = Ranking.of(a, "RON", base, o, Scoring.bundled(), InstalledPriceTest.T);
        return new SummaryPage(r, o, a, base, RO, found, climate);
    }

    static Resources.Found cluj() {
        return ResourcesTest.found(ResourcesTest.wind(4.1), null);
    }

    @Test
    @DisplayName("the sample house: the home, the priority, the recommended option, the tables, the findings")
    void sample() {
        String html = page(SampleAnswers.answers(), BaselineTest.CLUJ, cluj()).html();
        assertThat(html).contains("Energy assessment report", "4-person household", "owner-occupied house",
                "Your priority: lower upfront cost", "upfront cost carries the largest weight (35%)",
                "Ranked options", "Typical price", "Not recommended or does not apply", "Key findings");
        assertThat(html).containsAnyOf("RECOMMENDED · RANK 1", "A GOOD START · ADD-ON");
        // The sample house's first option is rooftop solar: total price = price per kWp × installed capacity.
        assertThat(html).contains("Total price = price per kWp × installed capacity", "/kWp × 1.3",
                "the price per kWp is the equipment price for each kilowatt-peak of panel capacity",
                "Equipment only, installation not included.");
    }

    @Test
    @DisplayName("what does not apply, with the reason: no wind, no stream, no animals, no garden for a boiler")
    void notApplicable() {
        SummaryPage p = page(SampleAnswers.answers(), BaselineTest.CLUJ, cluj());
        assertThat(p.notApplicable()).extracting(Left::name)
                .contains("Small wind turbine", "Small water turbine", "Biogas from manure", "Wood or pellet boiler",
                        "Wind turbine on the roof");
        assertThat(p.notApplicable()).filteredOn(l -> l.name().equals("Small wind turbine"))
                .extracting(Left::reason).containsExactly("too little wind at a 20 m tower here");
    }

    @Test
    @DisplayName("what was missing: the “don’t know” answers and data that was not there")
    void missing() {
        SummaryPage p = page(SampleAnswers.answers(), BaselineTest.CLUJ, cluj());
        assertThat(p.dontKnow()).containsExactly("basement or floor insulation");
        assertThat(p.dataGaps()).isEmpty();
        SummaryPage none = page(SampleAnswers.answers(), null, null);
        assertThat(none.dataGaps()).anyMatch(s -> s.startsWith("the climate")).anyMatch(s -> s.startsWith("the maps"));
        assertThat(none.html()).contains("What was missing", "You answered “don’t know” for: basement or floor insulation");
    }
}
