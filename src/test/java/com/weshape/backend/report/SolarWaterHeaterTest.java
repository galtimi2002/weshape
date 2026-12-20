package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.SolarWaterHeater.Result;
import com.weshape.backend.report.SolarWaterHeater.Status;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-solar-water-heater.md, on the Cluj sample house (4 people, gas). */
@DisplayName("Solar water heater")
class SolarWaterHeaterTest {

    static Result run(ObjectNode a, double pvout) {
        return SolarWaterHeater.of(a, "RO", "RON", Baseline.of(a, "RO", BaselineTest.CLUJ), pvout, InstalledPriceTest.T);
    }

    @Test
    @DisplayName("4 people: 3,200 kWh of heat, 60% × 1,220 ÷ 1,100 = 67% by the sun, gas saved through an 83% boiler")
    void sample() {
        ObjectNode a = SampleAnswers.answers();
        Result r = run(a, 1220);
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        assertThat(r.heatKwh()).isEqualTo(3200);
        assertThat(r.cover()).isCloseTo(0.60 * 1220 / 1100, within(1e-12));
        assertThat(r.said()).isFalse();
        assertThat(r.parts()).hasSize(1);
        assertThat(r.parts().get(0).energy()).isEqualTo(Energy.GAS);
        assertThat(r.parts().get(0).efficiency()).isEqualTo(0.83);
        double gas = 3200 * 0.60 * 1220 / 1100 / 0.83;
        assertThat(r.fuelSavedKwh()).isCloseTo(gas, within(1e-9));
        double pricePerKwh = 2180.0 / 650 / 11.0; // the gas bills, Romania 11.0 kWh/m³
        assertThat(r.savingFirstYear()).isCloseTo(gas * pricePerKwh, within(1e-6));
        assertThat(r.areaM2()).isEqualTo(Range.of(4, 6));
        assertThat(r.price()).isEqualTo(InstalledPrice.convert(SolarWaterHeater.EQUIPMENT_EUR, "EUR", "RON", InstalledPriceTest.T)
                .orElseThrow());
        assertThat(r.paybackYears().typical()).isCloseTo(Payback.years(r.price().typical(), r.savingFirstYear(), 0, 0, 0),
                within(1e-9));
        assertThat(r.co2SavedKg()).isCloseTo(gas * Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical() / 1000, within(1e-9));
    }

    @Test
    @DisplayName("the sun: never more than 85%; two people pay three quarters of the four-person price")
    void coverAndSize() {
        assertThat(run(SampleAnswers.answers(), 1900).cover()).isEqualTo(0.85);
        ObjectNode a = SampleAnswers.answers();
        a.put("people", 2);
        Result two = run(a, 1220);
        assertThat(two.price().typical()).isCloseTo(run(SampleAnswers.answers(), 1220).price().typical() * 0.75, within(1e-6));
    }

    @Test
    @DisplayName("without gas it takes electricity at 95%; tenants, no hot water, no room: not shown")
    void others() {
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", a.arrayNode().add("mains"));
        Result e = run(a, 1220);
        assertThat(e.parts().get(0).energy()).isEqualTo(Energy.ELECTRICITY);
        assertThat(e.parts().get(0).efficiency()).isEqualTo(0.95);

        ObjectNode t = SampleAnswers.answers();
        t.put("ownership", "rent");
        assertThat(run(t, 1220).status()).isEqualTo(Status.NOT_OWNER);
        ObjectNode h = SampleAnswers.answers();
        h.set("uses", h.arrayNode().add("appliances"));
        assertThat(run(h, 1220).status()).isEqualTo(Status.NO_HOT_WATER);
        ObjectNode p = SampleAnswers.answers();
        p.set("spaces", p.arrayNode().add("balcony"));
        assertThat(run(p, 1220).status()).isEqualTo(Status.NO_PLACE);
        assertThat(run(SampleAnswers.answers(), Double.NaN).status()).isEqualTo(Status.NO_SOLAR_DATA);
    }

    @Test
    @DisplayName("the page says what it replaces and where every figure comes from")
    void page() {
        Result r = run(SampleAnswers.answers(), 1220);
        ReportFormat usd = new ReportFormat("RO", UnitSystem.METRIC, "USD");
        String t = SituationPageTest.text(new SolarWaterHeaterPage(r, RooftopSolarTest.RO, usd, InstalledPriceTest.T).html());
        assertThat(t).contains("Size 4–6 m² of collector for 4 people, with a tank of about 300 L");
        assertThat(t).contains("Hot water a year about 3,200 kWh of heat");
        assertThat(t).contains("Covered by the sun about 67%");
        assertThat(t).contains("It replaces Piped gas: about " + RooftopSolarTest.RO.whole(r.fuelSavedKwh()) + " kWh a year less");
        assertThat(t).contains("It replaces: you did not tell us what heats your water, so we take piped gas (piped gas first,");
        assertThat(t).doesNotContain("the questions do not ask");
        assertThat(t).contains("Typical price").contains("Installation is not included");
    }

    private static ObjectNode said(String... hotWater) {
        ObjectNode a = SampleAnswers.answers();
        var arr = a.putObject("powers").putArray("hotWater");
        for (String h : hotWater) arr.add(h);
        return a;
    }

    private static String page(Result r) {
        ReportFormat usd = new ReportFormat("RO", UnitSystem.METRIC, "USD");
        return SituationPageTest.text(new SolarWaterHeaterPage(r, RooftopSolarTest.RO, usd, InstalledPriceTest.T).html());
    }

    @Test
    @DisplayName("KAN-349: what the person said heats the water is named, with no order sentence")
    void saidOne() {
        Result r = run(said("mains"), 1220);
        assertThat(r.said()).isTrue();
        assertThat(r.parts()).extracting(SolarWaterHeater.Part::energy).containsExactly(Energy.ELECTRICITY);
        String t = page(r);
        assertThat(t).contains("It replaces: what you said heats your water now, electricity. The heater’s efficiency is 95%");
        assertThat(t).doesNotContain("piped gas first").doesNotContain("did not tell us");
    }

    @Test
    @DisplayName("KAN-349: two said, half the heat each, each at its own efficiency and price")
    void saidTwo() {
        ObjectNode a = said("pipedGas", "mains");
        Result r = run(a, 1220);
        Baseline.Result b = Baseline.of(a, "RO", BaselineTest.CLUJ);
        double sun = 3200 * 0.60 * 1220 / 1100;
        double gas = sun / 2 / 0.83, el = sun / 2 / 0.95;
        double gasPrice = b.lines().stream().filter(l -> l.energy() == Energy.GAS).findFirst().orElseThrow().pricePerKwh();
        double elPrice = b.lines().stream().filter(l -> l.energy() == Energy.ELECTRICITY).findFirst().orElseThrow().pricePerKwh();
        assertThat(r.parts()).extracting(SolarWaterHeater.Part::energy).containsExactly(Energy.GAS, Energy.ELECTRICITY);
        assertThat(r.parts()).extracting(SolarWaterHeater.Part::share).containsExactly(0.5, 0.5);
        assertThat(r.fuelSavedKwh()).isCloseTo(gas + el, within(1e-9));
        assertThat(r.savingFirstYear()).isCloseTo(gas * gasPrice + el * elPrice, within(1e-6));
        String t = page(r);
        assertThat(t).contains("It replaces Piped gas and electricity, half each: about");
        assertThat(t).contains("It replaces: what you said heats your water now, piped gas and electricity, half each.");
        assertThat(t).contains("The heaters’ efficiency and your own prices: piped gas 83%,").contains("; electricity 95%,");
    }

    @Test
    @DisplayName("KAN-349: a solar water heater already there: not offered again, with what tops it up named")
    void alreadyHas() {
        Result alone = run(said("solarWater"), 1220);
        assertThat(alone.status()).isEqualTo(Status.ALREADY_HAS);
        assertThat(page(alone)).contains("Not needed: you already have a solar water heater.").doesNotContain("covers");

        Result withGas = run(said("solarWater", "pipedGas"), 1220);
        assertThat(withGas.status()).isEqualTo(Status.ALREADY_HAS);
        assertThat(withGas.topUp()).containsExactly(Energy.GAS);
        assertThat(page(withGas)).contains("Not needed: you already have a solar water heater. "
                + "Piped gas covers what the sun cannot, mostly in winter.");
    }
}
