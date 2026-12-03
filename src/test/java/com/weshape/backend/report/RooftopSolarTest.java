package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.Payback;
import com.weshape.backend.calc.Range;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPrice;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.RooftopSolar.Result;
import com.weshape.backend.report.RooftopSolar.Size;
import com.weshape.backend.report.RooftopSolar.Status;
import com.weshape.backend.report.RooftopSolar.Variant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-rooftop-solar.md, on the Cluj sample house. */
@DisplayName("Rooftop solar: two sizes, no export")
class RooftopSolarTest {

    static final ReportFormat RO = new ReportFormat("RO", UnitSystem.METRIC, "RON");
    /** The sample house: 4,674.7 kWh a year at 1,580 ÷ 1,170 lei/kWh; PVGIS 1,220 kWh/kWp. */
    static final double KWH = 4674.7, PRICE = 1580.0 / 1170, PVOUT = 1220;

    static Result run(ObjectNode a) {
        return RooftopSolar.of(a, RO, "RO", "RON", 46.77, KWH, PRICE, PVOUT, InstalledPriceTest.T);
    }

    @Test
    @DisplayName("the roof: half of 60 m² faces south, less the chimney's 2 m²: 28 m², about 4.3 kWp")
    void roof() {
        Result r = run(SampleAnswers.answers());
        assertThat(r.status()).isEqualTo(Status.SHOWN);
        assertThat(r.roofPlaneM2()).isCloseTo(28, within(1e-9));
        // 28 m² × 70% usable ÷ 4.6 m² per kWp.
        assertThat(r.roofKwp().typical()).isCloseTo(28 * 0.70 / 4.6, within(1e-9));
        assertThat(r.roofNotes()).hasSize(2);
        assertThat(r.yieldPerKwp()).isEqualTo(Range.exactly(1220)); // south: 100%
    }

    @Test
    @DisplayName("daytime: 1.3 kWp makes 1,586 kWh, 75% used at home (JRC), 1,587 lei saved the first year")
    void daytime() {
        Variant d = run(SampleAnswers.answers()).variants().get(0);
        assertThat(d.size()).isEqualTo(Size.DAYTIME);
        assertThat(d.kWp()).isEqualTo(1.3); // 4,674.7 ÷ 3 ÷ 1,220 = 1.28
        assertThat(d.productionKwh().typical()).isCloseTo(1586, within(1e-9));
        // 1,586 ÷ 4,674.7 = 0.339 of the year's use: just past 1/3, so a little under 75%.
        double t = (1586 / KWH - 1.0 / 3) / (0.5 - 1.0 / 3);
        double share = 0.75 - 0.25 * t;
        assertThat(d.usedKwh().typical()).isCloseTo(1586 * share, within(1e-6));
        assertThat(d.leftOverKwh().typical()).isCloseTo(1586 * (1 - share), within(1e-6));
        assertThat(d.savingFirstYear().typical()).isCloseTo(1586 * share * PRICE, within(1e-6));
        assertThat(d.co2SavedKg()).isCloseTo(1586 * share * Co2.electricity("RO").gPerKwh().typical() / 1000, within(1e-6));
    }

    @Test
    @DisplayName("price: the regional band for 1.3 kWp with its fixed part; payback with +3% a year and −0.5% panels")
    void money() {
        Variant d = run(SampleAnswers.answers()).variants().get(0);
        InstalledPrice.PerWatt perWatt = InstalledPrice.rooftopPvPerWatt("RO", "RON", InstalledPriceTest.T);
        assertThat(d.price()).isEqualTo(InstalledPrice.rooftopPv(perWatt, 1.3));
        assertThat(d.simplePayback().typical()).isCloseTo(d.price().typical() / d.savingFirstYear().typical(), within(1e-9));
        double years = Payback.years(d.price().typical(), d.savingFirstYear().typical(), 0.005, 12, 0.15 * d.price().typical());
        assertThat(d.paybackYears().typical()).isCloseTo(years, within(1e-6));
        assertThat(d.paybackYears().typical()).isLessThan(d.simplePayback().typical());
        assertThat(d.inverterCost()).isCloseTo(0.15 * d.price().typical(), within(1e-9));
        assertThat(d.netCash20()).isCloseTo(Payback.netCash(d.price().typical(), d.savingFirstYear().typical(), 0.005, 12,
                d.inverterCost()), within(1e-6));
    }

    @Test
    @DisplayName("yearly: 3.8 kWp makes about the year's use; only 30% is used at home, the rest is left over")
    void yearly() {
        List<Variant> v = run(SampleAnswers.answers()).variants();
        assertThat(v).hasSize(3); // and the larger one with a battery
        Variant y = v.get(1);
        assertThat(y.size()).isEqualTo(Size.YEARLY);
        assertThat(y.kWp()).isEqualTo(3.8);
        assertThat(y.roofLimited()).isFalse();
        double ratio = 3.8 * 1220 / KWH;
        double share = 0.50 - 0.20 * (ratio - 0.5) / 0.5;
        assertThat(y.usedKwh().typical()).isCloseTo(3.8 * 1220 * share, within(1e-6));
        assertThat(y.leftOverKwh().typical()).isGreaterThan(3000);
    }

    @Test
    @DisplayName("a small roof stops the yearly size: one size only when both end up the same")
    void smallRoof() {
        ObjectNode a = SampleAnswers.answers();
        ((ObjectNode) a.get("sizes").get("roof")).put("size", "small"); // 30 m²: 15 m² face south, 13 m² left
        Result r = run(a);
        Variant y = r.variants().get(r.variants().size() - 2); // the last before the battery
        assertThat(y.battery()).isNull();
        assertThat(y.kWp()).isLessThanOrEqualTo(r.roofKwp().typical());
        ((ObjectNode) a.get("sizes").get("roof")).put("m2", 8.0); // 4 m² face south, 2 m² after the chimney
        assertThat(run(a).status()).isEqualTo(Status.ROOF_TOO_SMALL);
    }

    @Test
    @DisplayName("kept free: a part not wanted is taken to be the sunny side; a window is left out with its margin")
    void keptFree() {
        ObjectNode a = SampleAnswers.answers();
        ((ObjectNode) a.get("keeps")).putObject("roofFront").putArray("whys").add("notWanted");
        ((ArrayNode) a.get("zones")).add("roofFront");
        assertThat(run(a).status()).isEqualTo(Status.ROOF_KEPT_FREE);

        ObjectNode b = SampleAnswers.answers();
        b.put("facing", "eastWest"); // both halves: 60 m²
        ((ObjectNode) b.get("keeps")).putObject("roofFront").putArray("whys").add("rules");
        ((ArrayNode) b.get("zones")).add("roofFront");
        assertThat(run(b).roofPlaneM2()).isCloseTo((60 - 2) * 0.5, within(1e-9));

        ObjectNode c = SampleAnswers.answers();
        ObjectNode w = ((ObjectNode) c.get("keeps")).putObject("roofFront");
        w.putArray("whys").add("window");
        w.put("windowW", 1.0).put("windowH", 1.2);
        ((ArrayNode) c.get("zones")).add("roofFront");
        assertThat(run(c).roofPlaneM2()).isCloseTo(30 - 2 - 3 * 3.2, within(1e-9)); // 1 m kept round the window
    }

    @Test
    @DisplayName("not shown: tenants, no roof, no electricity bill, no solar data")
    void notShown() {
        ObjectNode a = SampleAnswers.answers();
        a.put("ownership", "rent");
        assertThat(run(a).status()).isEqualTo(Status.NOT_OWNER);
        ObjectNode b = SampleAnswers.answers();
        b.set("spaces", b.arrayNode().add("balcony"));
        assertThat(run(b).status()).isEqualTo(Status.NO_ROOF);
        assertThat(RooftopSolar.of(SampleAnswers.answers(), RO, "RO", "RON", 46.77, 0, PRICE, PVOUT,
                InstalledPriceTest.T).status()).isEqualTo(Status.NO_ELECTRICITY);
        assertThat(RooftopSolar.of(SampleAnswers.answers(), RO, "RO", "RON", 46.77, KWH, PRICE, Double.NaN,
                InstalledPriceTest.T).status()).isEqualTo(Status.NO_SOLAR_DATA);
    }

    @Test
    @DisplayName("a north roof makes 40–55% of the best: a range of yield, and a larger yearly size")
    void north() {
        ObjectNode a = SampleAnswers.answers();
        a.put("facing", "north");
        Result r = run(a);
        assertThat(r.yieldPerKwp().low()).isCloseTo(0.40 * 1220, within(1e-9));
        assertThat(r.yieldPerKwp().high()).isCloseTo(0.55 * 1220, within(1e-9));
        List<Double> sizes = new ArrayList<>();
        r.variants().forEach(v -> sizes.add(v.kWp()));
        assertThat(sizes.get(0)).isGreaterThan(1.3);
    }

    @Test
    @DisplayName("with a battery: monthly cuts of a few hours call for 10–13 kWh (11.5); without cuts 1 kWh a kWp (4 kWh)")
    void battery() {
        Variant b = run(SampleAnswers.answers()).variants().get(2);
        assertThat(b.size()).isEqualTo(Size.YEARLY_WITH_BATTERY);
        assertThat(b.kWp()).isEqualTo(3.8);
        assertThat(b.battery().kwh()).isEqualTo(11.5);
        assertThat(b.battery().forCuts()).isTrue();
        double made = 3.8 * 1220;
        assertThat(b.usedKwh().typical()).isCloseTo(SelfConsumption.share(made / KWH, 11.5 / 3.8).typical() * made, within(1e-6));
        InstalledPrice.PerWatt perWatt = InstalledPrice.rooftopPvPerWatt("RO", "RON", InstalledPriceTest.T);
        InstalledPrice.PerWatt perKwh = InstalledPrice.batteryPerKwh("RO", "RON", InstalledPriceTest.T);
        Range price = InstalledPrice.rooftopPv(perWatt, 3.8).times(1.10).plus(perKwh.perWatt().times(11.5));
        assertThat(b.price().typical()).isCloseTo(price.typical(), within(1e-6));
        double replace = 0.15 * InstalledPrice.rooftopPv(perWatt, 3.8).typical() + perKwh.perWatt().typical() * 11.5;
        assertThat(b.netCash20()).isCloseTo(Payback.netCash(price.typical(), b.savingFirstYear().typical(), 0.005, 12, replace),
                within(1e-6));
        // 11.5 kWh × 90% usable ÷ 5–10 kWh a day of essentials.
        assertThat(b.battery().backupHours().low()).isCloseTo(11.5 * 0.9 / 10 * 24, within(1e-9));
        assertThat(b.battery().backupHours().high()).isCloseTo(11.5 * 0.9 / 5 * 24, within(1e-9));

        ObjectNode a = SampleAnswers.answers();
        a.put("cuts", "never");
        Variant quiet = run(a).variants().get(2);
        assertThat(quiet.battery().kwh()).isEqualTo(4.0); // 1 kWh a kWp, to the half kWh
        assertThat(quiet.battery().forCuts()).isFalse();
        assertThat(quiet.usedKwh().typical()).isGreaterThan(run(a).variants().get(1).usedKwh().typical());
    }

    /** The sample with its house drawn in the app: [east m] × [north m] round Cluj, gable, average pitch. */
    static ObjectNode drawn(double eastM, double northM) {
        ObjectNode a = SampleAnswers.answers();
        double lat = 46.77, lon = 23.6;
        double dLat = northM / 2 / 111195, dLon = eastM / 2 / (111195 * Math.cos(Math.toRadians(lat)));
        ObjectNode main = a.putArray("around").addObject().put("id", "me").put("main", true).put("heightM", 7);
        ArrayNode ring = main.putArray("outline");
        ring.addArray().add(lon - dLon).add(lat - dLat);
        ring.addArray().add(lon + dLon).add(lat - dLat);
        ring.addArray().add(lon + dLon).add(lat + dLat);
        ring.addArray().add(lon - dLon).add(lat + dLat);
        a.put("homeFor", "me");
        return a;
    }

    @Test
    @DisplayName("the roof drawn in the app: its south half (30 m² of plan at 35°), less the chimney kept free")
    void drawnRoof() {
        Result r = run(drawn(10, 6));
        double depth = 3 / Math.cos(Math.toRadians(35));
        double half = 30 / Math.cos(Math.toRadians(35)) * com.weshape.backend.calc.RoofPlanes.edgeShare(10, depth);
        assertThat(r.roofPlaneM2()).isCloseTo(half - 2, within(0.05));
        assertThat(r.yieldPerKwp()).isEqualTo(Range.exactly(1220)); // the half facing south
        assertThat(r.roofNotes().get(0)).startsWith("Roof drawn in the app: gabled, 35°");
    }

    @Test
    @DisplayName("a ridge running north–south: both halves, facing east and west")
    void drawnEastWest() {
        Result r = run(drawn(6, 10));
        double half = 30 / Math.cos(Math.toRadians(35))
                * com.weshape.backend.calc.RoofPlanes.edgeShare(10, 3 / Math.cos(Math.toRadians(35)));
        assertThat(r.roofPlaneM2()).isCloseTo(2 * half - 2, within(0.1));
        assertThat(r.yieldPerKwp().typical()).isCloseTo(1220 * 0.80, within(1e-6));
    }

    @Test
    @DisplayName("what was drawn on the roof replaces the chimney of the earlier step")
    void drawnThings() {
        ObjectNode a = drawn(10, 6);
        a.putArray("roofThings").addObject().put("kind", "skylight").put("x", 0).put("y", -2);
        double half = 30 / Math.cos(Math.toRadians(35))
                * com.weshape.backend.calc.RoofPlanes.edgeShare(10, 3 / Math.cos(Math.toRadians(35)));
        assertThat(run(a).roofPlaneM2()).isCloseTo(half - 3 * 2.8, within(0.05)); // 1 m kept round the skylight
    }

    @Test
    @DisplayName("a block of flats: no roof drawn, the size buttons as before")
    void block() {
        ObjectNode a = drawn(10, 6);
        a.put("noPlot", true);
        assertThat(run(a).roofPlaneM2()).isCloseTo(28, within(1e-9));
    }

    /** The drawn house with a 20 m block 15–25 m to its south. */
    static ObjectNode shaded() {
        ObjectNode a = drawn(10, 6);
        double lat = 46.77, lon = 23.6, k = 111195 * Math.cos(Math.toRadians(lat));
        ObjectNode b = ((ArrayNode) a.get("around")).addObject().put("id", "b1").put("kind", "building").put("heightM", 20);
        ArrayNode ring = b.putArray("outline");
        ring.addArray().add(lon - 10 / k).add(lat - 25 / 111195.0);
        ring.addArray().add(lon + 10 / k).add(lat - 25 / 111195.0);
        ring.addArray().add(lon + 10 / k).add(lat - 18 / 111195.0);
        ring.addArray().add(lon - 10 / k).add(lat - 18 / 111195.0);
        return a;
    }

    @Test
    @DisplayName("shade: a 20 m block 15 m south of the drawn house lowers the yield; the report says by what")
    void shadeFromABlock() {
        ObjectNode a = shaded();
        double lat = 46.77;
        ObjectNode b = (ObjectNode) a.get("around").get(1);
        Result r = RooftopSolar.of(a, RO, "RO", "RON", lat, KWH, PRICE, PVOUT, InstalledPriceTest.T, null, null);
        assertThat(r.shade()).isNotNull();
        assertThat(r.shade().yearLoss()).isBetween(0.05, 0.25);
        assertThat(r.yieldPerKwp().typical()).isCloseTo(1220 * (1 - r.shade().yearLoss()), within(1e-6));
        assertThat(r.roofNotes()).anySatisfy(n -> assertThat(n).startsWith("Shade: about").contains("building 1").contains("south"));
        // Pulled down since: no shade.
        b.put("gone", true);
        Result gone = RooftopSolar.of(a, RO, "RO", "RON", lat, KWH, PRICE, PVOUT, InstalledPriceTest.T, null, null);
        assertThat(gone.shade().yearLoss()).isZero();
        assertThat(gone.yieldPerKwp()).isEqualTo(Range.exactly(1220));
    }
}
