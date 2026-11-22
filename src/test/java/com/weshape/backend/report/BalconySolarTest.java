package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.BalconySolar.Result;
import com.weshape.backend.report.BalconySolar.Rule;
import com.weshape.backend.report.BalconySolar.Status;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-balcony-solar.md, on the Cluj sample house (a small balcony facing south). */
@DisplayName("Balcony solar: one or two upright panels, plugged in")
class BalconySolarTest {

    static final double KWH = RooftopSolarTest.KWH, PRICE = RooftopSolarTest.PRICE;
    /** About an upright panel facing south in Cluj, kWh per kWp a year. */
    static final double UPRIGHT = 830;
    static final double[] MONTHS = {55, 60, 75, 70, 65, 60, 65, 70, 75, 75, 55, 50};

    static Result run(ObjectNode a) {
        return BalconySolar.of(a, "RO", "RON", KWH, PRICE, UPRIGHT, MONTHS, InstalledPriceTest.T);
    }

    @Test
    @DisplayName("a small balcony: one 430 W panel makes 357 kWh, 75% used at home; the set's price converted")
    void small() {
        Result r = run(SampleAnswers.answers());
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        assertThat(r.panels()).isEqualTo(1);
        assertThat(r.productionKwh().typical()).isCloseTo(830 * 0.43, within(1e-9));
        assertThat(r.usedKwh().typical()).isCloseTo(830 * 0.43 * 0.75, within(1e-9)); // under 1/3 of the year's use
        assertThat(r.savingFirstYear().typical()).isCloseTo(830 * 0.43 * 0.75 * PRICE, within(1e-9));
        assertThat(r.price()).isEqualTo(InstalledPrice.convert(BalconySolar.ONE_PANEL_EUR, "EUR", "RON", InstalledPriceTest.T)
                .orElseThrow());
        assertThat(r.paybackYears().typical()).isCloseTo(Payback.years(r.price().typical(), r.savingFirstYear().typical(),
                Payback.PV_DEGRADATION, 0, 0), within(1e-6));
        assertThat(r.co2SavedKg()).isCloseTo(r.usedKwh().typical() * Co2.electricity("RO").gPerKwh().typical() / 1000,
                within(1e-9));
        assertThat(r.monthly()[0]).isCloseTo(55 * 0.43, within(1e-9));
    }

    @Test
    @DisplayName("a large balcony: two panels and the two-panel set's price")
    void large() {
        ObjectNode a = SampleAnswers.answers();
        ((ObjectNode) a.get("sizes").get("balcony")).put("size", "large");
        Result r = run(a);
        assertThat(r.panels()).isEqualTo(2);
        assertThat(r.watts()).isEqualTo(860);
        assertThat(r.price()).isEqualTo(InstalledPrice.convert(BalconySolar.TWO_PANELS_EUR, "EUR", "RON", InstalledPriceTest.T)
                .orElseThrow());
    }

    @Test
    @DisplayName("the direction: south asks PVGIS once, east–west twice (east and west), north once; not asked: east–west")
    void facing() {
        ObjectNode a = SampleAnswers.answers();
        assertThat(BalconySolar.aspects(a)).containsExactly(0);
        a.put("balconyFacing", "eastWest");
        assertThat(BalconySolar.aspects(a)).containsExactly(-90, 90);
        a.put("balconyFacing", "north");
        assertThat(BalconySolar.aspects(a)).containsExactly(180);
        a.remove("balconyFacing");
        assertThat(BalconySolar.aspects(a)).containsExactly(-90, 90);
        assertThat(run(a).facingAsked()).isFalse();
    }

    @Test
    @DisplayName("tenants too; the rules by country as the expert found them")
    void rules() {
        ObjectNode a = SampleAnswers.answers();
        a.put("ownership", "rent");
        Result r = run(a);
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        assertThat(r.tenant()).isTrue();
        assertThat(BalconySolar.rule("DE")).isEqualTo(Rule.ALLOWED);
        assertThat(BalconySolar.rule("HU")).isEqualTo(Rule.REPORTED_NOT_ALLOWED);
        assertThat(BalconySolar.rule("BR")).isEqualTo(Rule.NEEDS_APPROVAL);
        assertThat(BalconySolar.rule("RO")).isEqualTo(Rule.UNKNOWN);
    }

    @Test
    @DisplayName("not shown: no balcony, no electricity, no PVGIS answer (no guess)")
    void notShown() {
        ObjectNode a = SampleAnswers.answers();
        a.set("spaces", a.arrayNode().add("roof"));
        assertThat(run(a).status()).isEqualTo(Status.NO_BALCONY);
        assertThat(BalconySolar.of(SampleAnswers.answers(), "RO", "RON", 0, PRICE, UPRIGHT, null, InstalledPriceTest.T)
                .status()).isEqualTo(Status.NO_ELECTRICITY);
        assertThat(BalconySolar.of(SampleAnswers.answers(), "RO", "RON", KWH, PRICE, Double.NaN, null, InstalledPriceTest.T)
                .status()).isEqualTo(Status.NO_SOLAR_DATA);
    }

    @Test
    @DisplayName("the page: the rules, the figures and where they come from")
    void page() {
        Result r = run(SampleAnswers.answers());
        ReportFormat usd = new ReportFormat("RO", com.weshape.backend.model.UnitSystem.METRIC, "USD");
        String t = SituationPageTest.text(new BalconySolarPage(r, RooftopSolarTest.RO, usd, "Romania", InstalledPriceTest.T).html());
        assertThat(t).contains("We do not know the plug-in rule for Romania");
        assertThat(t).contains("Size 1 panel, about 430 W");
        assertThat(t).contains("Facing South, the panels upright: about 830 kWh a year for each kWp");
        assertThat(t).contains("Made a year 357 kWh");
        assertThat(t).contains("Used at home about 268 kWh (75%)");
        assertThat(t).contains("PVGIS (European Commission JRC) for a panel hanging upright, facing south");
        assertThat(t).contains("Jan 24");
        Range unused = r.leftOverKwh();
        assertThat(t).contains("Left over for you about " + RooftopSolarTest.RO.whole(unused.typical()) + " kWh a year");
    }
}
