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

    /** The sample with a block drawn round it (20 m east–west, 10 m north–south) and balconies on [walls]. */
    static ObjectNode drawn(double lengthM, int... walls) {
        ObjectNode a = RooftopSolarTest.drawn(20, 10);
        var list = a.putArray("balconies");
        for (int w : walls) list.addObject().put("wall", w).put("along", 0.5).put("level", 3).put("widthM", lengthM);
        a.putObject("place").put("lat", 46.77).put("lon", 23.6);
        return a;
    }

    @Test
    @DisplayName("the balcony drawn: the way its wall faces, one PVGIS direction (the outline counter-clockwise from south-west)")
    void drawnFacing() {
        // Side 0 runs west to east along the south: it faces south; side 1 east, side 2 north, side 3 west.
        assertThat(BalconySolar.aspects(drawn(2, 0))).containsExactly(0);
        assertThat(BalconySolar.aspects(drawn(2, 1))).containsExactly(-90);
        assertThat(BalconySolar.aspects(drawn(2, 2))).containsExactly(180);
        assertThat(BalconySolar.aspects(drawn(2, 3))).containsExactly(90);
        assertThat(BalconySolar.facing(drawn(2, 1))).isEqualTo("east");
        assertThat(run(drawn(2, 1)).facingAsked()).isTrue();
    }

    @Test
    @DisplayName("a corner flat with two balconies: the one facing nearer south")
    void drawnCorner() {
        assertThat(BalconySolar.aspects(drawn(2, 2, 3))).containsExactly(90); // north and west: west
        assertThat(BalconySolar.aspects(drawn(2, 1, 0))).containsExactly(0); // east and south: south
    }

    @Test
    @DisplayName("its length drawn: two panels from 3 m")
    void drawnLength() {
        assertThat(run(drawn(2.5, 0)).panels()).isEqualTo(1);
        assertThat(run(drawn(3, 0)).panels()).isEqualTo(2);
    }

    @Test
    @DisplayName("shade on the drawn balcony: a tall block right in front of it takes much of the direct light")
    void drawnShade() {
        ObjectNode a = drawn(2, 0); // the south side, on the 3rd level
        double lat = 46.77, lon = 23.6, k = 111195 * Math.cos(Math.toRadians(lat));
        ObjectNode b = ((com.fasterxml.jackson.databind.node.ArrayNode) a.get("around")).addObject().put("id", "b1")
                .put("kind", "building").put("heightM", 30);
        var ring = b.putArray("outline");
        ring.addArray().add(lon - 15 / k).add(lat - 22 / 111195.0);
        ring.addArray().add(lon + 15 / k).add(lat - 22 / 111195.0);
        ring.addArray().add(lon + 15 / k).add(lat - 14 / 111195.0);
        ring.addArray().add(lon - 15 / k).add(lat - 14 / 111195.0);
        Result r = BalconySolar.of(a, "RO", "RON", KWH, PRICE, UPRIGHT, MONTHS, InstalledPriceTest.T, null);
        assertThat(r.shade()).isNotNull();
        assertThat(r.shade().yearLoss()).isGreaterThan(0.1);
        assertThat(r.yieldPerKwp()).isCloseTo(UPRIGHT * (1 - r.shade().yearLoss()), within(1e-6));
        assertThat(run(drawn(2, 0)).shade().yearLoss()).isZero();
    }

    @Test
    @DisplayName("ticked but not drawn on the building: not counted (Gál Timea, 2026-12-04); answers from before drawing keep the size")
    void notDrawn() {
        ObjectNode a = SampleAnswers.answers();
        assertThat(run(a).status()).isEqualTo(Status.SHOWN); // no "balconies" at all: from before balconies were drawn
        a.putArray("balconies");
        assertThat(run(a).status()).isEqualTo(Status.NOT_DRAWN);
        assertThat(run(drawn(2, 0)).status()).isEqualTo(Status.SHOWN);
    }

    @Test
    @DisplayName("the plug-in limit by country caps the panels: two on 800 W, one on 600 W (the engineer, 2026-12-03)")
    void plugInLimit() {
        assertThat(BalconySolar.limitW("DE")).isEqualTo(800);
        assertThat(BalconySolar.limitW("RO")).isEqualTo(800);
        assertThat(BalconySolar.limitW("CH")).isEqualTo(600);
        assertThat(BalconySolar.limitW("nl")).isEqualTo(600);
        assertThat(BalconySolar.panelsUnder(800)).isEqualTo(2);
        assertThat(BalconySolar.panelsUnder(600)).isEqualTo(1);
    }
}
