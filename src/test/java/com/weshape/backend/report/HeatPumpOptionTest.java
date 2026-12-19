package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.calc.HeatPump;
import com.weshape.backend.calc.Range;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.HeatPumpOption.Result;
import com.weshape.backend.report.HeatPumpOption.Status;
import com.weshape.backend.report.HeatPumpOption.Variant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-heat-pump.md, on the Cluj sample house (gas, cool-temperate). */
@DisplayName("Heat pumps")
class HeatPumpOptionTest {

    static Result run(ObjectNode a) {
        return HeatPumpOption.of(a, "RO", "RON", Baseline.of(a, "RO", BaselineTest.CLUJ), BaselineTest.CLUJ,
                InstalledPriceTest.T);
    }

    @Test
    @DisplayName("the heat from the gas bills (16,265 kWh × 83%); air factor 3.4; at 1.35 lei/kWh it costs more to run than gas")
    void air() {
        ObjectNode a = SampleAnswers.answers();
        Baseline.Result base = Baseline.of(a, "RO", BaselineTest.CLUJ);
        Baseline.Line gas = base.lines().stream().filter(l -> l.energy() == Baseline.Energy.GAS).findFirst().orElseThrow();
        Result r = run(a);
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        assertThat(r.zone()).isEqualTo(HeatDemand.Zone.COOL_TEMPERATE);
        assertThat(r.heatKwh()).isCloseTo(gas.kwhYear().typical() * 0.83, within(1e-6));
        assertThat(r.fuelCost()).isCloseTo(gas.costYear(), within(1e-6));
        assertThat(r.variants()).hasSize(1); // no garden: no ground-source
        Variant air = r.variants().get(0);
        assertThat(air.factor()).isEqualTo(HeatPump.AIR_FIELD);
        assertThat(air.electricityKwh().typical()).isCloseTo(r.heatKwh() / 3.4, within(1e-6));
        double saving = gas.costYear() - r.heatKwh() / 3.4 * r.electricityPrice();
        assertThat(air.savingFirstYear().typical()).isCloseTo(saving, within(1e-6));
        assertThat(saving).isNegative();
        assertThat(air.paybackYears()).isNull();
        double ronPerEur = 4.6 / 0.93;
        assertThat(air.price().low()).isCloseTo(3500 * ronPerEur, within(1e-6));
        assertThat(air.co2SavedKg()).isCloseTo(gas.co2Kg().typical()
                - air.electricityKwh().typical() * Co2.electricity("RO").gPerKwh().typical() / 1000, within(1e-6));
    }

    @Test
    @DisplayName("with a garden: ground-source too, factor 4.3, the machine's price only (the boreholes coming soon), no payback")
    void ground() {
        ObjectNode a = SampleAnswers.answers();
        ((com.fasterxml.jackson.databind.node.ArrayNode) a.get("spaces")).add("garden");
        ((ObjectNode) a.get("sizes")).putObject("garden").put("size", "medium");
        Result r = run(a);
        assertThat(r.variants()).hasSize(2);
        Variant g = r.variants().get(1);
        assertThat(g.kind()).isEqualTo(HeatPump.Kind.GROUND);
        assertThat(g.factor()).isEqualTo(HeatPump.GROUND_FIELD);
        assertThat(g.price().typical()).isCloseTo(r.variants().get(0).price().typical(), within(1e-6));
        assertThat(g.paybackYears()).isNull();
        assertThat(g.replaceCost()).isCloseTo(r.variants().get(0).price().typical(), within(1e-6));
    }

    @Test
    @DisplayName("a basement wanted heated (KAN-215): its heat added, today's cost as if gas heated it too; the page says both")
    void wantedBasement() {
        ObjectNode a = SampleAnswers.answers();
        Result before = run(a);
        a.put("cellar", true).put("floorInsulation", "none").put("cellarHeat", "want").put("atticHeat", "no");
        a.put("livingM2", 100).put("cellarM2", 50).put("atticAreaM2", 0);
        Result r = run(a);
        // Today's heat per m² × 50 m² × 0.6.
        double basement = before.heatKwh() / 100 * 50 * 0.6;
        assertThat(r.heatTodayKwh()).isCloseTo(before.heatKwh(), within(1e-6));
        assertThat(r.costToday()).isCloseTo(before.fuelCost(), within(1e-6));
        assertThat(r.wanted().basementKwh()).isCloseTo(basement, within(1e-6));
        assertThat(r.wanted().atticKwh()).isZero();
        assertThat(r.wanted().areaNowM2()).isEqualTo(100);
        assertThat(r.wanted().areaWantedM2()).isEqualTo(150);
        assertThat(r.heatKwh()).isCloseTo(before.heatKwh() + basement, within(1e-6));
        double k = r.heatKwh() / before.heatKwh();
        assertThat(r.fuelCost()).isCloseTo(before.fuelCost() * k, within(1e-6));
        assertThat(r.fuelCo2Kg()).isCloseTo(before.fuelCo2Kg() * k, within(1e-6));
        assertThat(r.variants().get(0).electricityKwh().typical()).isCloseTo(r.heatKwh() / 3.4, within(1e-6));

        String t = SituationPageTest.text(new HeatPumpPage(r, SituationPageTest.RO, SituationPageTest.RO,
                InstalledPriceTest.T).html());
        assertThat(t).contains("for 100 m². With the basement you want to heat as well (150 m²)")
                .contains("(the home " + SituationPageTest.RO.whole(before.heatKwh()) + " + the basement "
                        + SituationPageTest.RO.whole(basement) + ")")
                .contains("if all of it were heated as today")
                .contains("Running cost against heating it all as today");

        // Nothing wanted: as before.
        a.put("cellarHeat", "no");
        assertThat(run(a).wanted()).isNull();
        assertThat(run(a).heatKwh()).isCloseTo(before.heatKwh(), within(1e-6));
    }

    @Test
    @DisplayName("not shown: no heating, tenants, no climate, a hot place")
    void notShown() {
        ObjectNode a = SampleAnswers.answers();
        a.set("uses", a.arrayNode().add("appliances"));
        assertThat(run(a).status()).isEqualTo(Status.NO_HEATING);
        ObjectNode t = SampleAnswers.answers();
        t.put("ownership", "rent");
        assertThat(run(t).status()).isEqualTo(Status.NOT_OWNER);
        ObjectNode n = SampleAnswers.answers();
        assertThat(HeatPumpOption.of(n, "RO", "RON", Baseline.of(n, "RO", null), null, InstalledPriceTest.T).status())
                .isEqualTo(Status.NO_CLIMATE);
        double[] lagos = {27.5, 28.5, 28.5, 28, 27.5, 26, 25.5, 25.5, 26, 26.5, 27.5, 27.5};
        assertThat(HeatPumpOption.of(n, "NG", "NGN", Baseline.of(n, "NG", lagos), lagos, InstalledPriceTest.T).status())
                .isEqualTo(Status.HOT_ZONE);
    }

    @Test
    @DisplayName("the page says plainly when it costs more to run")
    void page() {
        Result r = run(SampleAnswers.answers());
        String t = SituationPageTest.text(new HeatPumpPage(r, RooftopSolarTest.RO,
                new ReportFormat("RO", UnitSystem.METRIC, "USD"), InstalledPriceTest.T).html());
        assertThat(t).contains("YOUR HEATING TODAY About " + RooftopSolarTest.RO.whole(r.heatKwh()) + " kWh of heat a year from piped gas");
        assertThat(t).contains("a year more").contains("Pays back in never: it costs more to run");
        assertThat(t).contains("Fraunhofer ISE field trial");
        assertThat(t).contains("Bought again in year 15 the machine");
        assertThat(t).contains("Typical price").contains("Installation is not included");
    }
}
