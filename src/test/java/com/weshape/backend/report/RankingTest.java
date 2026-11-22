package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.Scoring;
import com.weshape.backend.calc.Scoring.Criterion;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.Ranking.Candidate;
import com.weshape.backend.report.Ranking.Left;
import com.weshape.backend.report.Ranking.Result;
import com.weshape.backend.report.Ranking.Scored;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-ranking.md, on the Cluj sample house (priority: lower upfront cost). */
@DisplayName("Ranking the options")
class RankingTest {

    static final Scoring S = Scoring.bundled();

    static Result run(ObjectNode a) {
        Assessment s = ReportPdfTest.sample();
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        Baseline.Result base = Baseline.of(a, "RO", BaselineTest.CLUJ);
        Resources.Found found = ResourcesTest.found(ResourcesTest.wind(4.1), null);
        var roof = ReportService.rooftopResult(s, a, f, base, found.solar());
        var balcony = ReportService.balconyResult(s, a, base, found.upright());
        var water = SolarWaterHeater.of(a, "RO", "RON", base, found.solar().pvout(), InstalledPriceTest.T);
        var heat = HeatPumpOption.of(a, "RO", "RON", base, BaselineTest.CLUJ, InstalledPriceTest.T);
        var boilers = BoilerOption.of(a, "RO", "RON", base, BaselineTest.CLUJ, InstalledPriceTest.T);
        var other = OtherOptions.of(a, "RO", "RON", base, BaselineTest.CLUJ, found, InstalledPriceTest.T);
        return Ranking.of(a, "RON", base, new Ranking.Options(roof, balcony, water, heat, boilers, other), S,
                InstalledPriceTest.T);
    }

    @Test
    @DisplayName("the sample house: the upfront weights; every score is the sum of its weighted points, best first")
    void sample() {
        Result r = run(SampleAnswers.answers());
        assertThat(r.priority()).isEqualTo(Scoring.Priority.UPFRONT);
        assertThat(r.weights()).isEqualTo(S.weights().get(Scoring.Priority.UPFRONT));
        assertThat(r.scored()).isNotEmpty();
        for (Scored s : r.scored()) {
            double sum = s.points().values().stream().mapToDouble(Double::doubleValue).sum();
            assertThat(s.score()).isCloseTo(sum, within(1e-9)).isBetween(0.0, 100.0);
            assertThat(s.label()).isEqualTo(Ranking.label(s.score()));
        }
        for (int i = 1; i < r.ranked().size(); i++) {
            assertThat(r.ranked().get(i - 1).score()).isGreaterThanOrEqualTo(r.ranked().get(i).score());
        }
        // The heat pump costs more to run than gas at 1.35 lei/kWh (heat pump step).
        assertThat(r.notRecommended()).extracting(Left::name).contains("Air-to-water heat pump");
        assertThat(r.notRecommended()).filteredOn(l -> l.name().equals("Air-to-water heat pump"))
                .extracting(Left::reason).first().asString().startsWith("no payback");
        assertThat(r.needsPrice()).extracting(Left::name).contains("Induction hob and pressure cooker");
        // Every rooftop size is somewhere: ranked, an add-on or not recommended.
        List<String> all = new ArrayList<>();
        r.scored().forEach(s -> all.add(s.candidate().name()));
        r.notRecommended().forEach(l -> all.add(l.name()));
        assertThat(all).anyMatch(n -> n.startsWith("Rooftop solar") && n.contains(" + ") && n.endsWith("kWh battery"));
        // The same panels without the battery say so, so the two are told apart.
        List<String> named = new ArrayList<>(all);
        r.needsPrice().forEach(l -> named.add(l.name()));
        assertThat(named).anyMatch(n -> n.startsWith("Rooftop solar") && n.endsWith(", no battery"));
    }

    @Test
    @DisplayName("the best value of every criterion gives 100 under every priority")
    void best() {
        double ronPerEur = 4.6 / 0.93;
        Candidate c = new Candidate("ideal", Range.exactly(450 * ronPerEur), 3.0, 1000, 1, 500, 0, 23, 100, 0.0,
                Range.exactly(1000), Range.exactly(3), Ranking.Cash.NONE);
        for (Scoring.Priority p : Scoring.Priority.values()) {
            Scored s = Ranking.score(c, p, S, "RON", InstalledPriceTest.T, 1000, 500);
            assertThat(s.score()).isCloseTo(100, within(1e-6));
            assertThat(s.values().get(Criterion.UPFRONT)).isCloseTo(450, within(1e-6));
        }
    }

    @Test
    @DisplayName("tenants: no rooftop solar or heat pump among the options")
    void tenant() {
        ObjectNode a = SampleAnswers.answers();
        a.put("ownership", "rent");
        Result r = run(a);
        List<String> names = new ArrayList<>();
        r.scored().forEach(s -> names.add(s.candidate().name()));
        r.notRecommended().forEach(l -> names.add(l.name()));
        assertThat(names).noneMatch(n -> n.startsWith("Rooftop solar") || n.contains("heat pump"));
    }

    @Test
    @DisplayName("the page: the criteria with their weights and scales, a bar for each option, what was not ranked")
    void page() {
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        String html = new RankingPage(run(SampleAnswers.answers()), S, f, InstalledPriceTest.T).html();
        assertThat(html).contains("How the options were ranked", "lower upfront cost", "Payback time", "35%",
                "Fit score of each option, by criterion", "(log scale)", "Not ranked", "Not recommended",
                "Needs a price", "our estimate");
    }
}
