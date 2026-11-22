package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Firewood;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.BoilerOption.Kind;
import com.weshape.backend.report.BoilerOption.Result;
import com.weshape.backend.report.BoilerOption.Status;
import com.weshape.backend.report.BoilerOption.Variant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-boilers.md, on the Cluj sample house with a garden. */
@DisplayName("Log and pellet boilers")
class BoilerOptionTest {

    static Result run(ObjectNode a) {
        return BoilerOption.of(a, "RO", "RON", Baseline.of(a, "RO", BaselineTest.CLUJ), BaselineTest.CLUJ,
                InstalledPriceTest.T);
    }

    static ObjectNode withGarden() {
        ObjectNode a = SampleAnswers.answers();
        ((ArrayNode) a.get("spaces")).add("garden");
        ((ObjectNode) a.get("sizes")).putObject("garden").put("size", "medium");
        return a;
    }

    /** Gas and 6 stacked m³ of hardwood a year at 300 lei: above 15 MWh of heat. */
    static ObjectNode withWood() {
        ObjectNode a = withGarden();
        ((ArrayNode) a.get("sources")).add("wood");
        a.put("firewoodAmount", 6).put("firewoodUnit", "stacked").put("firewoodKind", "hardwood").put("firewoodPrice", 300);
        return a;
    }

    @Test
    @DisplayName("gas and wood: both boilers; the log boiler at the person's wood price, the pellet boiler without a price")
    void shown() {
        ObjectNode a = withWood();
        Baseline.Result base = Baseline.of(a, "RO", BaselineTest.CLUJ);
        Baseline.Line gas = base.lines().stream().filter(l -> l.energy() == Baseline.Energy.GAS).findFirst().orElseThrow();
        Baseline.Line wood = base.lines().stream().filter(l -> l.energy() == Baseline.Energy.FIREWOOD).findFirst().orElseThrow();
        Result r = run(a);
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        double heat = gas.kwhYear().typical() * 0.83 + wood.kwhYear().typical() * 0.70;
        assertThat(r.heatKwh()).isCloseTo(heat, within(1e-6));
        assertThat(r.fuelCost()).isCloseTo(gas.costYear() + wood.costYear(), within(1e-6));
        assertThat(r.variants()).extracting(Variant::kind).containsExactly(Kind.LOG, Kind.PELLET);

        Variant log = r.variants().get(0);
        assertThat(log.fuelKwh().typical()).isCloseTo(heat / 0.81, within(1e-6));
        assertThat(log.amount().typical()).isCloseTo(heat / 0.81 / Firewood.Kind.HARDWOOD.kwhPerM3.typical(), within(1e-6));
        assertThat(log.fuelPricePerKwh()).isCloseTo(wood.pricePerKwh(), within(1e-9));
        assertThat(log.savingFirstYear().typical())
                .isCloseTo(r.fuelCost() - heat / 0.81 * wood.pricePerKwh(), within(1e-6));
        assertThat(log.savingFirstYear().low()).isLessThan(log.savingFirstYear().high());
        double ronPerEur = 4.6 / 0.93;
        assertThat(log.price().low()).isCloseTo(5900 * ronPerEur, within(1e-6));
        assertThat(log.price().high()).isCloseTo(10200 * ronPerEur, within(1e-6));
        assertThat(log.netCash20()).isNotNull();
        assertThat(log.co2SavedKg()).isCloseTo(r.fuelCo2Kg()
                - Co2.kg(com.weshape.backend.calc.Range.exactly(heat / 0.81), Co2.perKwh(Co2.Fuel.FIREWOOD)).typical(),
                within(1e-6));
        assertThat(log.co2SavedKg()).isPositive();

        Variant pellet = r.variants().get(1);
        assertThat(pellet.hasMoney()).isFalse();
        assertThat(pellet.fuelCostYear()).isNull();
        assertThat(pellet.paybackYears()).isNull();
        assertThat(pellet.amount().typical()).isCloseTo(heat / 0.78 / 5000 * 1000, within(1e-6)); // kg
        assertThat(pellet.price().low()).isCloseTo(3500 * ronPerEur, within(1e-6));
    }

    @Test
    @DisplayName("not shown: a flat, no garden, tenants, no heating; the gas house alone is below 15 MWh")
    void notShown() {
        ObjectNode flat = withWood();
        flat.put("type", "flat");
        assertThat(run(flat).status()).isEqualTo(Status.NOT_A_HOUSE);
        assertThat(run(SampleAnswers.answers()).status()).isEqualTo(Status.NO_GARDEN);
        ObjectNode t = withWood();
        t.put("ownership", "rent");
        assertThat(run(t).status()).isEqualTo(Status.NOT_OWNER);
        ObjectNode cold = withWood();
        cold.set("uses", cold.arrayNode().add("appliances"));
        assertThat(run(cold).status()).isEqualTo(Status.NO_HEATING);
        Result low = run(withGarden());
        assertThat(low.status()).isEqualTo(Status.LOW_DEMAND);
        assertThat(low.heatKwh()).isBetween(1000.0, 15000.0);
        assertThat(BoilerOption.of(withWood(), "RO", "RON", Baseline.of(withWood(), "RO", null), null,
                InstalledPriceTest.T).status()).isEqualTo(Status.NO_CLIMATE);
    }

    @Test
    @DisplayName("the same European shop prices for every country, in euros")
    void bands() {
        assertThat(BoilerOption.band("KE", com.weshape.backend.prices.CountryTable.Income.LOWER_MIDDLE).log().low())
                .isEqualTo(5900);
        assertThat(BoilerOption.band("US", com.weshape.backend.prices.CountryTable.Income.HIGH).pellet().high())
                .isEqualTo(12000);
        assertThat(BoilerOption.band("HU", com.weshape.backend.prices.CountryTable.Income.HIGH).currency()).isEqualTo("EUR");
    }

    @Test
    @DisplayName("the page: our estimate marked, the pellet price asked for, the reason when not shown")
    void page() {
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        ReportFormat usd = new ReportFormat("RO", UnitSystem.METRIC, "USD");
        String html = new BoilerPage(run(withWood()), f, usd, InstalledPriceTest.T).html();
        assertThat(html).contains("Wood and pellet boilers", "Log boiler (wood gasification)", "Pellet boiler",
                "Equipment price", "ask the local price (per bag or tonne)", "stacked m³",
                "We do not guess wood or pellet prices", "1,000 L buffer tank", "Installation, a chimney liner");
        String low = new BoilerPage(run(withGarden()), f, usd, InstalledPriceTest.T).html();
        assertThat(low).contains("Not recommended").doesNotContain("<table");
    }
}
