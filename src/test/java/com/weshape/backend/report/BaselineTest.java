package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.DegreeDays;
import com.weshape.backend.calc.HeatDemand;
import com.weshape.backend.report.Baseline.Energy;
import com.weshape.backend.report.Baseline.Line;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-21-baseline-today.md: what the home uses and pays today. */
@DisplayName("The baseline: what the home uses and pays today")
class BaselineTest {

    /** About the monthly averages of Cluj-Napoca (°C), January first. */
    static final double[] CLUJ = {-1.5, 0.5, 5, 10.5, 15, 19.5, 21.5, 21, 15.5, 10, 4.5, -0.5};

    private static Line line(Baseline.Result r, Energy e) {
        return r.lines().stream().filter(l -> l.energy() == e).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("the sample house in Cluj: electricity and gas from January–March bills, at its own prices")
    void sampleHouse() {
        // Electricity 420 + 390 + 360 kWh for 567 + 527 + 486 lei; gas 250 + 220 + 180 m³ for 840 + 740 + 600 lei.
        var r = Baseline.of(SampleAnswers.answers(), "RO", CLUJ);
        assertThat(r.flags()).isEmpty();

        Line e = line(r, Energy.ELECTRICITY);
        assertThat(e.amountYear()).isCloseTo(4674.7, within(0.1));
        assertThat(e.pricePerKwh()).isCloseTo(1580.0 / 1170, within(1e-9)); // 1.35 lei/kWh, from the bills
        assertThat(e.costYear()).isCloseTo(6312.9, within(0.1));
        assertThat(e.co2Kg().typical())
                .isCloseTo(4674.7 * Co2.electricity("RO").gPerKwh().typical() / 1000, within(0.1));

        Line g = line(r, Energy.GAS);
        assertThat(g.amountYear()).isCloseTo(1478.66, within(0.01)); // m³
        assertThat(g.amountUnit()).isEqualTo("m3");
        assertThat(g.kwhYear().typical()).isCloseTo(1478.66 * 11.0, within(0.5)); // Romania 11.0 kWh/m³
        assertThat(g.costYear()).isCloseTo(4959.2, within(0.1)); // 3.35 lei/m³ from the bills
        assertThat(g.pricePerKwh()).isCloseTo(2180.0 / 650 / 11.0, within(1e-9));
        assertThat(g.co2Kg().typical())
                .isCloseTo(g.kwhYear().typical() * Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical() / 1000, within(0.1));

        assertThat(r.costYear()).isCloseTo(6312.9 + 4959.2, within(0.2));
        assertThat(r.kwhYear().typical()).isCloseTo(4674.7 + 16265.2, within(1.0));
    }

    @Test
    @DisplayName("a yearly total or an average month is used as it is")
    void yearAndAverage() {
        ObjectNode a = SampleAnswers.answers();
        a.put("useYear", true).put("electricityYearKwh", 4200).put("paidYear", 5670);
        a.put("gasUseYear", true).put("gasYearAmount", 1350).put("gasYearPaid", 4520);
        var r = Baseline.of(a, "RO", CLUJ);
        assertThat(line(r, Energy.ELECTRICITY).costYear()).isEqualTo(5670);
        assertThat(line(r, Energy.ELECTRICITY).pricePerKwh()).isCloseTo(1.35, within(1e-9));
        assertThat(line(r, Energy.GAS).amountYear()).isEqualTo(1350);
        assertThat(line(r, Energy.GAS).costYear()).isEqualTo(4520);

        a.put("useYear", false).put("useAverage", true).put("electricityAverageKwh", 350).put("paidAverage", 472.5);
        var avg = line(Baseline.of(a, "RO", CLUJ), Energy.ELECTRICITY);
        assertThat(avg.amountYear()).isEqualTo(4200);
        assertThat(avg.costYear()).isCloseTo(5670, within(1e-9));
    }

    @Test
    @DisplayName("without the climate: three months × 4, flagged")
    void noClimate() {
        var r = Baseline.of(SampleAnswers.answers(), "RO", null);
        assertThat(line(r, Energy.ELECTRICITY).amountYear()).isEqualTo(1170 * 4);
        assertThat(line(r, Energy.GAS).amountYear()).isEqualTo(650 * 4);
        assertThat(r.flags()).contains(Baseline.NO_CLIMATE);
    }

    @Test
    @DisplayName("summer gas bills: hot water from the bills, heating from the building (120 m², 1960–89, older double glazing)")
    void summerGas() {
        ObjectNode a = SampleAnswers.answers();
        a.set("months", JsonNodeFactory.instance.arrayNode().add(5).add(6).add(7));
        a.set("gasAmount", JsonNodeFactory.instance.arrayNode().add(30).add(28).add(30));
        a.set("gasPaid", JsonNodeFactory.instance.arrayNode().add(100).add(94).add(100));
        var r = Baseline.of(a, "RO", CLUJ);
        assertThat(r.flags()).contains(Baseline.HEATING_FROM_BUILDING);
        // 120 m² × 160 kWh/m² (1960–89) = 19,200 kWh of heat; ÷ 0.83 (gas boiler) ÷ 11.0 kWh/m³.
        double heating = 120 * 160 / 0.83 / 11.0;
        assertThat(line(r, Energy.GAS).amountYear()).isCloseTo(88 * 4 + heating, within(0.01));
        assertThat(line(r, Energy.GAS).costYear()).isCloseTo((88 * 4 + heating) * 294 / 88, within(0.01));
    }

    @Test
    @DisplayName("summer gas bills with a basement (KAN-215): its ceiling and a heated basement or attic change the building's heat")
    void summerGasBasement() {
        ObjectNode a = SampleAnswers.answers();
        a.set("months", JsonNodeFactory.instance.arrayNode().add(5).add(6).add(7));
        a.set("gasAmount", JsonNodeFactory.instance.arrayNode().add(30).add(28).add(30));
        a.set("gasPaid", JsonNodeFactory.instance.arrayNode().add(100).add(94).add(100));
        double hotWater = 88 * 4;
        // Unheated basement, ceiling not known (not insulated): 1960–89 → (0.964 + 0.976) / 2 = 0.970.
        a.put("cellar", true).put("floorInsulation", "unknown").put("cellarHeat", "no");
        double uninsulated = 120 * 160 * 0.970 / 0.83 / 11.0;
        assertThat(line(Baseline.of(a, "RO", CLUJ), Energy.GAS).amountYear()).isCloseTo(hotWater + uninsulated, within(0.01));
        // Insulated: (0.904 + 0.928) / 2 = 0.916.
        a.put("floorInsulation", "insulated");
        double insulated = 120 * 160 * 0.916 / 0.83 / 11.0;
        assertThat(line(Baseline.of(a, "RO", CLUJ), Energy.GAS).amountYear()).isCloseTo(hotWater + insulated, within(0.01));
        // Drawn: 100 m² lived in, a 60 m² basement heated now (× 0.6) and a 42 m² attic heated now (× 1).
        a.put("livingM2", 100).put("cellarM2", 60).put("atticAreaM2", 42).put("cellarHeat", "now").put("atticHeat", "now");
        double drawn = (100 + 0.6 * 60 + 42) * 160 / 0.83 / 11.0;
        assertThat(line(Baseline.of(a, "RO", CLUJ), Energy.GAS).amountYear()).isCloseTo(hotWater + drawn, within(0.01));
        // No basement: on the ground, as before.
        a.put("cellar", false).put("atticHeat", "no").remove("livingM2");
        assertThat(line(Baseline.of(a, "RO", CLUJ), Energy.GAS).amountYear())
                .isCloseTo(hotWater + 120 * 160 / 0.83 / 11.0, within(0.01));
    }

    @Test
    @DisplayName("firewood and pellets: the season's amount × the price given")
    void woodAndPellets() {
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("wood").add("pellets"));
        a.put("firewoodAmount", 8).put("firewoodUnit", "stacked").put("firewoodKind", "hardwood").put("firewoodPrice", 300);
        a.put("pelletsAmount", 120).put("pelletsUnit", "bag").put("pelletsPrice", 25);
        var r = Baseline.of(a, "RO", CLUJ);
        Line wood = line(r, Energy.FIREWOOD);
        assertThat(wood.costYear()).isEqualTo(2400);
        assertThat(wood.kwhYear().typical()).isCloseTo(8 * 1800, within(1e-6)); // hardwood 1,800 kWh per stacked m³
        Line pellets = line(r, Energy.PELLETS);
        assertThat(pellets.costYear()).isEqualTo(3000);
        assertThat(pellets.kwhYear().typical()).isCloseTo(120 * 15 / 1000.0 * 5000, within(1e-6)); // 15 kg bags, 5,000 kWh/t
        assertThat(r.lines()).extracting(Line::energy).doesNotContain(Energy.GAS);
    }

    @Test
    @DisplayName("bottled gas: 3 bottles in a winter month and 1 in a summer month make about 21.6 a year in Cluj")
    void bottles() {
        double[] hdd = DegreeDays.heating(CLUJ);
        assertThat(Baseline.bottlesAYear(3, 1, hdd)).isCloseTo(21.63, within(0.01));
        assertThat(Baseline.bottlesAYear(3, 1, null)).isEqualTo(24);
        assertThat(Baseline.bottlesAYear(2, 2, hdd)).isCloseTo(24, within(1e-9));

        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("gasBottles"));
        a.put("gasBottlesWinter", 3).put("gasBottlesSummer", 1).put("bottleSize", 11).put("bottleUnit", "kg").put("bottlePrice", 120);
        Line b = line(Baseline.of(a, "RO", CLUJ), Energy.GAS_BOTTLES);
        assertThat(b.costYear()).isCloseTo(21.63 * 120, within(1.5));
        assertThat(b.kwhYear().typical()).isCloseTo(21.63 * 11 * 12.8, within(2.0)); // 12.8 kWh per kg
    }

    @Test
    @DisplayName("district heat: all year or the heating season (Cluj: October–April, 7 months); not on the bill: flagged")
    void district() {
        assertThat(Baseline.heatingMonths(DegreeDays.heating(CLUJ))).isEqualTo(7);
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("district"));
        a.put("districtPerMonth", 400).put("districtWholeYear", false).put("districtHeatAmount", 1.2).put("districtUnit", "gcal");
        var r = Baseline.of(a, "RO", CLUJ);
        Line d = line(r, Energy.DISTRICT_HEAT);
        assertThat(d.costYear()).isEqualTo(2800);
        assertThat(d.kwhYear().typical()).isCloseTo(1.2 * 7 * 1163, within(1.0)); // 1 Gcal = 1,163 kWh
        assertThat(r.flags()).contains(Baseline.DISTRICT_CO2_ESTIMATE);
        assertThat(d.co2Kg().typical()).isCloseTo(1.2 * 7 * 1163 * 0.240, within(1.0)); // 240 g/kWh, as gas

        a.put("districtWholeYear", true).put("districtNotOnBill", true);
        var all = Baseline.of(a, "RO", CLUJ);
        assertThat(line(all, Energy.DISTRICT_HEAT).costYear()).isEqualTo(4800);
        assertThat(line(all, Energy.DISTRICT_HEAT).kwhYear()).isNull();
        assertThat(all.flags()).contains(Baseline.DISTRICT_HEAT_UNKNOWN);
    }

    @Test
    @DisplayName("the expert's zone from the heating need: Cluj cool-temperate, Lisbon mild, Lagos no heating")
    void zones() {
        assertThat(Baseline.zone(2539)).isEqualTo(HeatDemand.Zone.COOL_TEMPERATE);
        assertThat(Baseline.zone(4200)).isEqualTo(HeatDemand.Zone.COLD);
        assertThat(Baseline.zone(900)).isEqualTo(HeatDemand.Zone.MILD);
        assertThat(Baseline.zone(5)).isEqualTo(HeatDemand.Zone.HOT_HUMID);
    }

    @Test
    @DisplayName("a generator is not counted, and says so")
    void generator() {
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("generator"));
        assertThat(Baseline.of(a, "RO", CLUJ).flags()).contains(Baseline.GENERATOR_NOT_COUNTED);
    }

    @Test
    @DisplayName("a flat drawn in a block: its heating by where it is, not a whole house's")
    void flatInABlock() {
        ObjectNode a = SampleAnswers.answers();
        a.set("months", JsonNodeFactory.instance.arrayNode().add(5).add(6).add(7));
        a.set("gasAmount", JsonNodeFactory.instance.arrayNode().add(30).add(28).add(30));
        a.set("gasPaid", JsonNodeFactory.instance.arrayNode().add(100).add(94).add(100));
        a.put("noPlot", true);
        a.putArray("around").addObject().put("id", "block").put("main", true).put("floors", 5);
        ObjectNode flat = a.putObject("flatSpot").put("wall", 0).put("along", 0.5).put("level", 3)
                .put("widthM", 10).put("depthM", 8).put("heightM", 2.7);
        flat.putArray("windows").addObject().put("s", 3).put("z", 1.2).put("w", 3).put("h", 2);
        double factor = com.weshape.backend.calc.FlatPosition.factor(10, 8, false, false, false, 6);
        assertThat(factor).isBetween(0.35, 0.5);
        var r = Baseline.of(a, "RO", CLUJ);
        double heating = 120 * 160 * factor / 0.83 / 11.0;
        assertThat(line(r, Energy.GAS).amountYear()).isCloseTo(88 * 4 + heating, within(0.01));
    }

    /** A drawn flat, 10 × 8 m with 6 m² of windows, on [level] of a block of [floors] levels. */
    static ObjectNode flat(int level, int floors) {
        ObjectNode a = SampleAnswers.answers();
        a.put("noPlot", true);
        a.putArray("around").addObject().put("id", "block").put("main", true).put("floors", floors);
        ObjectNode flat = a.putObject("flatSpot").put("wall", 0).put("along", 0.5).put("level", level)
                .put("widthM", 10).put("depthM", 8).put("heightM", 2.7);
        flat.putArray("windows").addObject().put("s", 3).put("z", 1.2).put("w", 3).put("h", 2);
        return a;
    }

    static double factor(ObjectNode a) {
        return Baseline.factorForTest(a, "RO", CLUJ);
    }

    @Test
    @DisplayName("where the flat is, read from the drawing: top floor, ground floor, corner")
    void flatPositionRead() {
        double middle = com.weshape.backend.calc.FlatPosition.factor(10, 8, false, false, false, 6);
        assertThat(factor(flat(3, 5))).isCloseTo(middle, within(1e-12));
        assertThat(factor(flat(5, 5))).isCloseTo(com.weshape.backend.calc.FlatPosition.factor(10, 8, false, true, false, 6), within(1e-12));
        assertThat(factor(flat(1, 5))).isCloseTo(com.weshape.backend.calc.FlatPosition.factor(10, 8, false, false, true, 6), within(1e-12));
        double corner = com.weshape.backend.calc.FlatPosition.factor(10, 8, true, false, false, 6);
        ObjectNode inCorner = flat(3, 5);
        ((ObjectNode) inCorner.get("flatSpot")).put("end", 1);
        assertThat(factor(inCorner)).isCloseTo(corner, within(1e-12));
        ObjectNode cornerWindow = flat(3, 5);
        ((ObjectNode) cornerWindow.get("flatSpot").get("windows").get(0)).put("corner", 1.0);
        assertThat(factor(cornerWindow)).isCloseTo(com.weshape.backend.calc.FlatPosition.factor(10, 8, true, false, false, 6), within(1e-12));
    }

    @Test
    @DisplayName("KAN-346: the flat's real floor area from the contract weighs its windows; not known: A × B")
    void flatRealArea() {
        ObjectNode given = flat(3, 5);
        given.put("flatFloorAreaM2", 60);
        assertThat(factor(given)).isCloseTo(com.weshape.backend.calc.FlatPosition.factor(10, 8, false, false, false, 6, 60),
                within(1e-12));
        ObjectNode unknown = flat(3, 5);
        unknown.put("flatFloorAreaUnknown", true);
        assertThat(factor(unknown)).isCloseTo(com.weshape.backend.calc.FlatPosition.factor(10, 8, false, false, false, 6),
                within(1e-12));
    }

    @Test
    @DisplayName("a house, or a flat without its sizes: heated as a house")
    void notAFlat() {
        assertThat(factor(SampleAnswers.answers())).isEqualTo(1);
        ObjectNode noSizes = flat(3, 5);
        ((ObjectNode) noSizes.get("flatSpot")).remove("widthM");
        assertThat(factor(noSizes)).isEqualTo(1);
    }
}
