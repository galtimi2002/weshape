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
        assertThat(r.replaces()).isEqualTo(Energy.GAS);
        assertThat(r.efficiency()).isEqualTo(0.83);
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
        assertThat(e.replaces()).isEqualTo(Energy.ELECTRICITY);
        assertThat(e.efficiency()).isEqualTo(0.95);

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
        assertThat(t).contains("we take what heats the water now as piped gas");
        assertThat(t).contains("Equipment price").contains("Installation is not included");
    }
}
