package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Range;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** How the report uses what powers what today (Gál Timea, 2026-12-04, agreed with the engineer). */
@DisplayName("The report with what powers what today")
class PowersReportTest {

    private static Line line(Baseline.Result r, Energy e) {
        return r.lines().stream().filter(l -> l.energy() == e).findFirst().orElseThrow();
    }

    /** The sample house (electricity and piped gas in Cluj), saying what powers what. */
    private static ObjectNode sample(String heating, String hotWater, String cooking) {
        ObjectNode a = SampleAnswers.answers();
        ObjectNode p = a.putObject("powers");
        p.putArray("appliances").add("mains");
        p.putArray("heating").add(heating);
        p.putArray("hotWater").add(hotWater);
        p.putArray("cooking").add(cooking);
        return a;
    }

    @Test
    @DisplayName("gas that only cooks is the same every month: winter bills are not taken as heating")
    void gasThatOnlyCooks() {
        var heats = Baseline.of(sample("pipedGas", "pipedGas", "pipedGas"), "RO", BaselineTest.CLUJ);
        assertThat(line(heats, Energy.GAS).amountYear()).isCloseTo(1478.66, within(0.01)); // as before
        var cooks = Baseline.of(sample("wood", "mains", "pipedGas"), "RO", BaselineTest.CLUJ);
        assertThat(line(cooks, Energy.GAS).amountYear()).isCloseTo(650 * 4, within(0.01)); // 3 months × 4
    }

    @Test
    @DisplayName("the generator's fuel counts in the cost of today, when it was asked")
    void generatorFuel() {
        ObjectNode a = SampleAnswers.answers();
        a.putArray("sources").add("mains").add("pipedGas").add("generator");
        assertThat(Baseline.of(a, "RO", BaselineTest.CLUJ).flags()).contains(Baseline.GENERATOR_NOT_COUNTED);
        a.put("generatorFuelPerMonth", 250);
        var r = Baseline.of(a, "RO", BaselineTest.CLUJ);
        assertThat(r.flags()).doesNotContain(Baseline.GENERATOR_NOT_COUNTED);
        assertThat(line(r, Energy.GENERATOR).costYear()).isEqualTo(3000);
        assertThat(line(r, Energy.GENERATOR).kwhYear()).isNull();
        assertThat(r.costYear()).isCloseTo(line(r, Energy.ELECTRICITY).costYear() + line(r, Energy.GAS).costYear() + 3000,
                within(1e-6));
    }

    @Test
    @DisplayName("with the price of a litre or a gallon, the litres the generator burns are known")
    void generatorLitres() {
        ObjectNode a = SampleAnswers.answers();
        a.putArray("sources").add("mains").add("generator");
        a.put("generatorFuelPerMonth", 250);
        a.put("generatorFuelPrice", 7.5);
        a.put("generatorFuelPriceUnit", "litre");
        var litre = line(Baseline.of(a, "RO", BaselineTest.CLUJ), Energy.GENERATOR);
        assertThat(litre.amountUnit()).isEqualTo("litre");
        assertThat(litre.amountYear()).isCloseTo(400, within(1e-9)); // 3000 / 7.5
        assertThat(litre.costYear()).isEqualTo(3000);
        a.put("generatorFuelPrice", 3.785411784 * 7.5);
        a.put("generatorFuelPriceUnit", "gallon");
        var gallon = line(Baseline.of(a, "RO", BaselineTest.CLUJ), Energy.GENERATOR);
        assertThat(gallon.amountYear()).isCloseTo(400, within(1e-9)); // the same fuel, priced per gallon
    }

    @Test
    @DisplayName("cooking: what the cooking runs on, not any gas the home has")
    void cookingFuel() {
        ObjectNode gasHome = SampleAnswers.answers();
        var before = OtherOptions.cooking(gasHome, Set.of("cooking"), Baseline.of(gasHome, "RO", BaselineTest.CLUJ),
                "RO", BaselineTest.CLUJ, 300);
        assertThat(before.today()).isEqualTo(OtherOptions.Today.GAS); // no powers: any gas cooks, as before
        ObjectNode woodStove = sample("pipedGas", "pipedGas", "wood");
        var now = OtherOptions.cooking(woodStove, Set.of("cooking"), Baseline.of(woodStove, "RO", BaselineTest.CLUJ),
                "RO", BaselineTest.CLUJ, 300);
        assertThat(now.today()).isNotEqualTo(OtherOptions.Today.GAS);
    }

    @Test
    @DisplayName("water boiled on the stove: a solar water heater saves what the stove burns")
    void stoveHotWater() {
        ObjectNode a = sample("pipedGas", "stove", "gasBottles");
        Line gas = new Line(Energy.GAS, 800, "m3", Range.exactly(8000), 400, 0.05, Range.exactly(1600));
        Line bottles = new Line(Energy.GAS_BOTTLES, 24, "bottle", Range.exactly(3400), 1200, 0.35, Range.exactly(800));
        var baseline = new Baseline.Result(List.of(gas, bottles), 1600, Range.exactly(11400), Range.exactly(2400), Set.of());
        assertThat(SolarWaterHeater.replaced(baseline, Powers.of(a, "hotWater")).orElseThrow().energy())
                .isEqualTo(Energy.GAS_BOTTLES);
    }

    @Test
    @DisplayName("the report's situation says what powers what now")
    void situation() {
        ObjectNode a = sample("pipedGas", "mains", "gasBottles");
        var facts = Situation.of(a, new ReportFormat("RO", UnitSystem.METRIC, "RON"));
        var now = facts.stream().filter(f -> f.label().equals("POWERED NOW BY")).findFirst().orElseThrow();
        assertThat(now.value()).isEqualTo(
                "Lights and appliances: electricity; cooking: gas bottles; heating: piped gas; hot water: electricity");
        assertThat(Situation.of(SampleAnswers.answers(), new ReportFormat("RO", UnitSystem.METRIC, "RON")))
                .noneMatch(f -> f.label().equals("POWERED NOW BY"));
    }
}
