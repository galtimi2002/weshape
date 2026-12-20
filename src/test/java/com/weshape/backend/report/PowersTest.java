package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.AnswersCheck;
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

/** What powers each use today (Gál Timea, 2026-12-04, agreed with the engineer). */
class PowersTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private static ObjectNode powers(String use, String... by) {
        ObjectNode a = F.objectNode();
        var arr = a.putObject("powers").putArray(use);
        for (String b : by) arr.add(b);
        return a;
    }

    @Test
    @DisplayName("hot water boiled on the stove is made with what the cooking runs on")
    void stove() {
        ObjectNode a = powers("hotWater", "stove");
        ((ObjectNode) a.get("powers")).putArray("cooking").add("gasBottles").add("wood");
        assertThat(Powers.known(a)).isTrue();
        assertThat(Powers.of(a, "hotWater")).containsExactlyInAnyOrder("gasBottles", "wood");
        assertThat(Powers.known(F.objectNode())).isFalse();
    }

    @Test
    @DisplayName("a solar water heater saves what the person heats the water with, not the first fuel they pay for")
    void solarWaterReplacesWhatHeatsTheWater() {
        Line gas = new Line(Energy.GAS, 800, "m3", Range.exactly(8000), 400, 0.05, Range.exactly(1600));
        Line elec = new Line(Energy.ELECTRICITY, 3000, "kWh", Range.exactly(3000), 600, 0.2, Range.exactly(900));
        var baseline = new Baseline.Result(List.of(gas, elec), 1000, Range.exactly(11000), Range.exactly(2500), Set.of());
        var guessed = SolarWaterHeater.replaced(baseline).orElseThrow();
        assertThat(guessed.said()).isFalse();
        assertThat(guessed.lines()).extracting(Line::energy).containsExactly(Energy.GAS);
        var said = SolarWaterHeater.replaced(baseline, Set.of("mains")).orElseThrow();
        assertThat(said.said()).isTrue();
        assertThat(said.lines()).extracting(Line::energy).containsExactly(Energy.ELECTRICITY);
        assertThat(SolarWaterHeater.replaced(baseline, new java.util.LinkedHashSet<>(List.of("pipedGas", "mains")))
                .orElseThrow().lines()).extracting(Line::energy).containsExactly(Energy.GAS, Energy.ELECTRICITY);
    }

    @Test
    @DisplayName("the answers may say what powers what; an unknown use or power is named")
    void checked() {
        ObjectNode a = SampleAnswers.answers();
        ObjectNode p = a.putObject("powers");
        p.putArray("hotWater").add("mains");
        p.putArray("pool").add("heatPump");
        assertThat(AnswersCheck.check(a, UnitSystem.METRIC).errors()).isEmpty();
        p.putArray("garage").add("mains");
        p.putArray("cooking").add("coal");
        assertThat(AnswersCheck.check(a, UnitSystem.METRIC).errors())
                .containsEntry("powers", "unknown use garage")
                .containsEntry("powers.cooking", "unknown value");
    }
}
