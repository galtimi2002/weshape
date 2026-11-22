package com.weshape.backend.report;

import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.report.Ranking.Candidate;
import com.weshape.backend.report.Sensitivity.Confidence;
import com.weshape.backend.report.Sensitivity.Row;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-sensitivity.md. */
@DisplayName("Sensitivity: how robust are the results")
public class SensitivityTest {

    static final Scoring S = Scoring.bundled();

    @Test
    @DisplayName("the sample house: a payback row for every ranked option, shorter when energy costs more")
    void payback() {
        Ranking.Result r = RankingTest.run(SampleAnswers.answers());
        Sensitivity.Result s = Sensitivity.of(r, S);
        assertThat(s.payback()).hasSize(r.scored().size()).isNotEmpty();
        for (Row row : s.payback()) {
            assertThat(row.years()).hasSize(Sensitivity.STEPS.length);
            for (int i = 1; i < row.years().length; i++) {
                if (row.years()[i - 1] != null && row.years()[i] != null) {
                    assertThat(row.years()[i]).isLessThanOrEqualTo(row.years()[i - 1]);
                }
            }
        }
        Candidate c = r.scored().get(0).candidate();
        double expected = Payback.years(c.price().typical(), c.savingFirstYear() * 1.4, c.cash().degradation(),
                c.cash().replaceYear(), c.cash().replaceCost());
        assertThat(s.payback().get(0).years()[4]).isCloseTo(expected, within(1e-9));
    }

    @Test
    @DisplayName("heating: only the fuel it replaces changes; the heat pump that costs more to run today")
    void fuelOnly() {
        Ranking.Result r = RankingTest.run(SampleAnswers.answers());
        Sensitivity.Result s = Sensitivity.of(r, S);
        assertThat(s.fuelOnly()).extracting(Row::name).contains("Air-to-water heat pump");
        Row hp = s.fuelOnly().stream().filter(x -> x.name().equals("Air-to-water heat pump")).findFirst().orElseThrow();
        assertThat(hp.years()[2]).isNull(); // costs more to run at today's prices
        Candidate c = r.candidates().stream().filter(x -> x.name().equals("Air-to-water heat pump")).findFirst().orElseThrow();
        double saving = c.cash().todayCost() * 1.4 - (c.cash().todayCost() - c.savingFirstYear());
        Double expected = saving > 0 ? Payback.years(c.price().typical(), saving, 0, c.cash().replaceYear(),
                c.cash().replaceCost()) : null;
        assertThat(hp.years()[4]).isEqualTo(expected);
    }

    @Test
    @DisplayName("the ranking: the first option named, the other priorities, confidence the lower of the two")
    void ranking() {
        Ranking.Result r = RankingTest.run(SampleAnswers.answers());
        Sensitivity.Result s = Sensitivity.of(r, S);
        assertThat(s.weights().first()).isEqualTo(r.ranked().isEmpty() ? r.addOns().get(0).candidate().name()
                : r.ranked().get(0).candidate().name());
        assertThat(s.others()).hasSize(Scoring.Priority.values().length - 1).doesNotContainKey(r.priority());
        assertThat(s.confidence()).hasSize(r.scored().size());
        for (Confidence c : s.confidence()) {
            assertThat(c.overall()).isIn(c.resource(), c.economics());
            if (c.resource().equals("Low") || c.economics().equals("Low")) assertThat(c.overall()).isEqualTo("Low");
        }
        assertThat(Sensitivity.confidence(new Candidate("Rooftop solar, 3.8 kWp + 11.5 kWh battery", null, null, 0, 0, 0, 0, 0,
                0, null, null, null, Ranking.Cash.NONE)).overall()).isEqualTo("Low");
    }

    @Test
    @DisplayName("the page: the tables, does the ranking hold, what would change it, installation coming soon")
    void page() {
        Ranking.Result r = RankingTest.run(SampleAnswers.answers());
        String t = SituationPageTest.text(new SensitivityPage(Sensitivity.of(r, S), r,
                new ReportFormat("RO", UnitSystem.METRIC, "RON")).html());
        assertThat(t).contains("Sensitivity: how robust are the results?", "Payback when energy prices change (years)",
                "−40%", "Today’s prices", "+40%", "Heating: when only the fuel you use today changes",
                "Does the ranking hold?", "What would change the result", "Confidence by option",
                "Coming soon on our website");
        assertThat(SensitivityPage.step(-0.2)).isEqualTo("−20%");
    }
}
