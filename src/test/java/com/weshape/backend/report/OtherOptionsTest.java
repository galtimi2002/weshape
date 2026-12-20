package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Biogas;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.calc.SelfConsumption;
import com.weshape.backend.calc.Wind;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.CountryTable;
import com.weshape.backend.prices.InstalledPriceTest;
import com.weshape.backend.report.OtherOptions.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.weshape.backend.report.ResourcesTest.found;
import static com.weshape.backend.report.ResourcesTest.river;
import static com.weshape.backend.report.ResourcesTest.wind;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** docs/decisions/2026-11-22-wind-water-biogas-cooking.md, on the Cluj sample house. */
@DisplayName("Small wind, micro-hydro, biogas, clean cooking")
class OtherOptionsTest {

    static final double RON_PER_USD = 4.6;

    static Result run(ObjectNode a, Resources.Found found) {
        return OtherOptions.of(a, "RO", "RON", Baseline.of(a, "RO", BaselineTest.CLUJ), BaselineTest.CLUJ, found,
                InstalledPriceTest.T);
    }

    static ObjectNode withField() {
        ObjectNode a = SampleAnswers.answers();
        ((ArrayNode) a.get("spaces")).add("land");
        ((ObjectNode) a.get("sizes")).putObject("land").put("size", "large");
        a.put("wind", "open");
        return a;
    }

    @org.junit.jupiter.api.Test
    @DisplayName("enough land for a turbine: open land of a field, or a free garden of at least 4,000 m²")
    void enoughLand() {
        ObjectNode a = SampleAnswers.answers();
        assertThat(OtherOptions.enoughLand(a)).isFalse();
        ((ArrayNode) a.get("spaces")).add("garden");
        ((ObjectNode) a.get("sizes")).putObject("garden").put("m2", 3_900);
        assertThat(OtherOptions.enoughLand(a)).isFalse();
        ((ObjectNode) a.get("sizes")).putObject("garden").put("m2", 4_200);
        assertThat(OtherOptions.enoughLand(a)).isTrue();
        // A garden picked as "large" is not a field: only typed or drawn m² count for it.
        ((ObjectNode) a.get("sizes")).putObject("garden").put("size", "large");
        assertThat(OtherOptions.enoughLand(a)).isFalse();
        assertThat(OtherOptions.enoughLand(withField())).isTrue();
    }

    /** The sample house with its plot drawn (w × h m) and its garden free as said. */
    static ObjectNode withPlot(double w, double h, String free) {
        ObjectNode a = SampleAnswers.answers();
        ((ArrayNode) a.get("spaces")).add("garden");
        ArrayNode plot = a.putArray("plot");
        for (double[] c : com.weshape.backend.calc.TurbineSpotTest.rect(0, 0, w, h)) plot.addArray().add(c[0]).add(c[1]);
        a.put("gardenFree", free);
        ((ObjectNode) a.get("sizes")).putObject("garden").put("m2", w * h);
        a.put("wind", "open");
        return a;
    }

    @Test
    @DisplayName("a drawn plot: the turbine needs a free spot 30 m from every side, not just 4,000 m²")
    void roomOnPlot() {
        assertThat(OtherOptions.roomOnPlot(withPlot(80, 80, "all"))).isEqualTo(OtherOptions.Room.FITS);
        // 4,000 m², long and narrow: the m² no longer decide.
        ObjectNode narrow = withPlot(20, 200, "all");
        assertThat(OtherOptions.roomOnPlot(narrow)).isEqualTo(OtherOptions.Room.NO_ROOM);
        assertThat(OtherOptions.enoughLand(narrow)).isFalse();
        assertThat(OtherOptions.roomOnPlot(withPlot(80, 80, "none"))).isEqualTo(OtherOptions.Room.NO_ROOM);
        // Only part free, nothing drawn: no spot.
        assertThat(OtherOptions.roomOnPlot(withPlot(80, 80, "part"))).isEqualTo(OtherOptions.Room.NO_ROOM);
        // No plot, or the free part not said (an older assessment): the m² decide.
        ObjectNode old = withPlot(80, 80, "all");
        old.remove("gardenFree");
        assertThat(OtherOptions.roomOnPlot(old)).isNull();
        assertThat(OtherOptions.roomOnPlot(SampleAnswers.answers())).isNull();
        assertThat(OtherOptions.WIND_SETBACK_M).isCloseTo(30, within(1e-9));
    }

    @Test
    @DisplayName("wind on a drawn plot: shown on a square 80 m plot, NO_ROOM on a narrow one")
    void windOnPlot() {
        assertThat(run(withPlot(80, 80, "all"), found(wind(8), null)).wind().status())
                .isEqualTo(OtherOptions.WindStatus.SHOWN);
        assertThat(run(withPlot(20, 200, "all"), found(wind(8), null)).wind().status())
                .isEqualTo(OtherOptions.WindStatus.NO_ROOM);
    }

    /** The free parts drawn on the plot: rectangles x, y, w, h m from its south-west corner. */
    static ObjectNode withParts(ObjectNode a, double[]... parts) {
        ArrayNode list = a.putArray("gardenParts");
        for (double[] p : parts) {
            ArrayNode part = list.addArray();
            for (double[] c : com.weshape.backend.calc.TurbineSpotTest.rect(p[0], p[1], p[2], p[3])) part.addArray().add(c[0]).add(c[1]);
        }
        return a;
    }

    @Test
    @DisplayName("only part of the garden free: a free part in the middle fits, strips along the edges do not, "
            + "and one good part among several is enough")
    void partsFree() {
        // 120 × 120 m plot, its middle 40 × 40 m free: 60 m from the sides.
        assertThat(OtherOptions.roomOnPlot(withParts(withPlot(120, 120, "part"), new double[]{40, 40, 40, 40}))).isEqualTo(OtherOptions.Room.FITS);
        // Two strips 20 m wide along the south and the west side: at most 20 m in.
        assertThat(OtherOptions.roomOnPlot(withParts(withPlot(120, 120, "part"),
                new double[]{0, 0, 120, 20}, new double[]{0, 0, 20, 120}))).isEqualTo(OtherOptions.Room.NO_ROOM);
        // The same strips and the middle too: the middle is enough.
        ObjectNode both = withParts(withPlot(120, 120, "part"),
                new double[]{0, 0, 120, 20}, new double[]{0, 0, 20, 120}, new double[]{40, 40, 40, 40});
        assertThat(OtherOptions.roomOnPlot(both)).isEqualTo(OtherOptions.Room.FITS);
        assertThat(run(both, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.SHOWN);
        // "All free" ignores parts left over from before.
        assertThat(OtherOptions.roomOnPlot(withParts(withPlot(80, 80, "all"), new double[]{0, 0, 10, 10}))).isEqualTo(OtherOptions.Room.FITS);
    }

    @Test
    @DisplayName("the other checks come first, and open land of a field still counts beside a narrow plot")
    void windOnPlotCombinations() {
        // A large plot does not help without the wind, or for tenants.
        assertThat(run(withPlot(80, 80, "all"), found(wind(4), null)).wind().status())
                .isEqualTo(OtherOptions.WindStatus.TOO_LITTLE_WIND);
        ObjectNode rented = withPlot(80, 80, "all");
        rented.put("ownership", "rent");
        assertThat(run(rented, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.NOT_OWNER);
        assertThat(run(withPlot(80, 80, "all"), found(null, null)).wind().status())
                .isEqualTo(OtherOptions.WindStatus.NO_WIND_DATA);
        // A narrow plot, but a field as well (an older assessment's open land): the field counts.
        ObjectNode field = withPlot(20, 200, "all");
        ((ArrayNode) field.get("spaces")).add("land");
        ((ObjectNode) field.get("sizes")).putObject("land").put("size", "large");
        assertThat(OtherOptions.roomOnPlot(field)).isEqualTo(OtherOptions.Room.NO_ROOM);
        assertThat(run(field, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.SHOWN);
        // A plot that is "no plot of my own": the m² decide again, and 6,400 m² are enough.
        ObjectNode noPlot = withPlot(80, 80, "all");
        noPlot.put("noPlot", true);
        assertThat(OtherOptions.roomOnPlot(noPlot)).isNull();
        assertThat(OtherOptions.enoughLand(noPlot)).isTrue();
    }

    /** Their house (a 10 × 10 m block in the plot's south-west corner, h m tall) as the map gives it: [lon, lat]. */
    static ObjectNode withHouse(ObjectNode a, double h) {
        ArrayNode around = a.putArray("around");
        ObjectNode house = around.addObject().put("main", true).put("id", "home").put("heightM", h);
        ArrayNode outline = house.putArray("outline");
        for (double[] c : com.weshape.backend.calc.TurbineSpotTest.rect(0, 0, 10, 10)) outline.addArray().add(c[1]).add(c[0]);
        return a;
    }

    /** A tree of the map x, y m from the plot's south-west corner. */
    static ObjectNode tree(ObjectNode a, double x, double y, double h, boolean gone) {
        double[] c = com.weshape.backend.calc.TurbineSpotTest.rect(x, y, 1, 1).get(0);
        ((ArrayNode) a.get("around")).addObject().put("kind", "tree").put("lat", c[0]).put("lon", c[1])
                .put("heightM", h).put("gone", gone);
        return a;
    }

    @Test
    @DisplayName("the expert's 10 m above anything within 150 m: a 15 m tree in the middle shelters the plot, "
            + "far away or gone it does not")
    void sheltered() {
        assertThat(OtherOptions.roomOnPlot(withHouse(withPlot(80, 80, "all"), 7))).isEqualTo(OtherOptions.Room.FITS);
        ObjectNode middle = tree(withHouse(withPlot(80, 80, "all"), 7), 40, 40, 15, false);
        assertThat(OtherOptions.roomOnPlot(middle)).isEqualTo(OtherOptions.Room.SHELTERED);
        assertThat(run(middle, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.SHELTERED);
        // A 10 m tree is allowed (20 m tower − 10 m).
        assertThat(OtherOptions.roomOnPlot(tree(withHouse(withPlot(80, 80, "all"), 7), 40, 40, 10, false)))
                .isEqualTo(OtherOptions.Room.FITS);
        // 300 m away, or cut down: no matter.
        assertThat(OtherOptions.roomOnPlot(tree(withHouse(withPlot(80, 80, "all"), 7), 340, 40, 15, false)))
                .isEqualTo(OtherOptions.Room.FITS);
        assertThat(OtherOptions.roomOnPlot(tree(withHouse(withPlot(80, 80, "all"), 7), 40, 40, 15, true)))
                .isEqualTo(OtherOptions.Room.FITS);
        // Their own house counts too: 12 m is taller than 10 m.
        assertThat(OtherOptions.roomOnPlot(withHouse(withPlot(80, 80, "all"), 12))).isEqualTo(OtherOptions.Room.SHELTERED);
        // Not far enough from the sides comes first.
        assertThat(OtherOptions.roomOnPlot(tree(withHouse(withPlot(20, 200, "all"), 7), 10, 100, 15, false)))
                .isEqualTo(OtherOptions.Room.NO_ROOM);
    }

    @Test
    @DisplayName("the report says why when sheltered, and the summary names it")
    void shelteredPage() {
        var r = run(tree(withHouse(withPlot(80, 80, "all"), 7), 40, 40, 15, false), found(wind(8), null));
        var f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        String html = new OtherOptionsPage(r, f, new ReportFormat("RO", UnitSystem.METRIC, "USD")).html();
        assertThat(html).contains("must stand 10" + ReportFormat.NBSP + "m above anything within 150" + ReportFormat.NBSP + "m")
                .contains("taller than 10" + ReportFormat.NBSP + "m").contains("How we checked the place").contains("own rules (distances from homes, roads and power lines, noise limits, permits): coming soon");
    }

    @Test
    @DisplayName("no room for the 5 kW turbine (30 m from the sides), but for the 1 kW one on its 16.8 m tower (25.2 m): "
            + "the 1 kW one is shown, and the page says why not the larger")
    void oneKw() {
        assertThat(Wind.setbackM(Wind.ONE_KW.towerM())).isCloseTo(25.2, within(1e-9));
        assertThat(Wind.tallestAroundM(Wind.ONE_KW.towerM())).isCloseTo(6.8, within(1e-9));
        // 55 × 55 m: 27.5 m in at the middle.
        ObjectNode a = withPlot(55, 55, "all");
        assertThat(OtherOptions.roomOnPlot(a, Wind.FIVE_KW)).isEqualTo(OtherOptions.Room.NO_ROOM);
        assertThat(OtherOptions.roomOnPlot(a, Wind.ONE_KW)).isEqualTo(OtherOptions.Room.FITS);
        var r = run(a, found(wind(8), null));
        OtherOptions.WindResult w = r.wind();
        assertThat(w.status()).isEqualTo(OtherOptions.WindStatus.SHOWN);
        assertThat(w.turbine()).isEqualTo(Wind.ONE_KW);
        assertThat(w.larger()).isEqualTo(OtherOptions.WindStatus.NO_ROOM);
        assertThat(w.kwhYear().typical()).isCloseTo(1 * 8760 * 0.17, within(1e-6));
        assertThat(w.price().low()).isCloseTo(700 * 1 * RON_PER_USD / 0.93, within(1e-6));
        var f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        String html = new OtherOptionsPage(r, f, new ReportFormat("RO", UnitSystem.METRIC, "USD")).html();
        assertThat(html).contains("A 5" + ReportFormat.NBSP + "kW turbine does not fit")
                .contains("1" + ReportFormat.NBSP + "kW on a 16.8" + ReportFormat.NBSP + "m tower")
                .contains("25.2" + ReportFormat.NBSP + "m for a 1 kW one");
        // A 7 m house is too tall for the 1 kW turbine's 16.8 m tower (6.8 m), not for the 5 kW one's (10 m).
        assertThat(OtherOptions.roomOnPlot(withHouse(withPlot(55, 55, "all"), 7), Wind.ONE_KW))
                .isEqualTo(OtherOptions.Room.SHELTERED);
        assertThat(OtherOptions.roomOnPlot(withHouse(withPlot(80, 80, "all"), 7), Wind.FIVE_KW))
                .isEqualTo(OtherOptions.Room.FITS);
        // The 5 kW one fits: it is the one shown.
        OtherOptions.WindResult big = run(withPlot(80, 80, "all"), found(wind(8), null)).wind();
        assertThat(big.turbine()).isEqualTo(Wind.FIVE_KW);
        assertThat(big.larger()).isNull();
    }

    @Test
    @DisplayName("the report: NO_ROOM names the distance and a 1 kW turbine coming soon; the country rules are coming soon")
    void windOnPlotPage() {
        var r = run(withPlot(20, 200, "all"), found(wind(8), null));
        var f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        String html = new OtherOptionsPage(r, f, new ReportFormat("RO", UnitSystem.METRIC, "USD")).html();
        assertThat(html).contains("no free spot on your plot is 30" + ReportFormat.NBSP + "m from every side")
                .contains("A smaller 1 kW turbine on its lower tower does not fit either").contains("coming soon")
                .contains("How we checked the place").contains("own rules (distances from homes, roads and power lines, noise limits, permits): coming soon");
    }

    static Baseline.Line electricity(ObjectNode a) {
        return Baseline.of(a, "RO", BaselineTest.CLUJ).lines().stream()
                .filter(l -> l.energy() == Baseline.Energy.ELECTRICITY).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("wind: 5 kW at 17% = 7,446 kWh; used at home as for solar without a battery; $5,000–8,000 per kW")
    void wind_() {
        ObjectNode a = withField();
        OtherOptions.WindResult w = run(a, found(wind(8), null)).wind();
        assertThat(w.status()).isEqualTo(OtherOptions.WindStatus.SHOWN);
        assertThat(w.hub().verdict()).isEqualTo(Wind.Verdict.GOOD);
        assertThat(w.kwhYear().typical()).isCloseTo(5 * 8760 * 0.17, within(1e-6));
        Baseline.Line e = electricity(a);
        double share = SelfConsumption.share(w.kwhYear().typical() / e.amountYear(), 0).typical();
        assertThat(w.usedKwh().typical()).isCloseTo(share * w.kwhYear().typical(), within(1e-6));
        assertThat(w.usedKwh().typical()).isLessThanOrEqualTo(e.amountYear());
        assertThat(w.saving().typical()).isCloseTo(w.usedKwh().typical() * e.pricePerKwh(), within(1e-6));
        // The same European equipment price for every country, €700–2,400 per kW, in lei.
        assertThat(w.price().low()).isCloseTo(700 * 5 * RON_PER_USD / 0.93, within(1e-6));
        assertThat(w.price().high()).isCloseTo(2400 * 5 * RON_PER_USD / 0.93, within(1e-6));
        assertThat(w.netCash20()).isNotNull();
        assertThat(w.co2SavedKg()).isCloseTo(w.usedKwh().typical() * Co2.electricity("RO").gPerKwh().typical() / 1000,
                within(1e-6));
    }

    @Test
    @DisplayName("wind not shown: too little wind, no field (or less than 4,000 m²), tenants, no data")
    void windNot() {
        assertThat(run(withField(), found(wind(4), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.TOO_LITTLE_WIND);
        assertThat(run(SampleAnswers.answers(), found(wind(8), null)).wind().status())
                .isEqualTo(OtherOptions.WindStatus.NO_LAND);
        ObjectNode small = withField();
        ((ObjectNode) small.get("sizes")).putObject("land").put("size", "large").put("m2", 2000);
        assertThat(run(small, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.NO_LAND);
        ObjectNode t = withField();
        t.put("ownership", "rent");
        assertThat(run(t, found(wind(8), null)).wind().status()).isEqualTo(OtherOptions.WindStatus.NOT_OWNER);
        assertThat(run(withField(), found(null, null)).wind().status()).isEqualTo(OtherOptions.WindStatus.NO_WIND_DATA);
        assertThat(run(withField(), null).wind().status()).isEqualTo(OtherOptions.WindStatus.NO_WIND_DATA);
    }

    @Test
    @DisplayName("water: 810 W all year as in the resource table; worth at most the home's use at its price; no price")
    void hydro() {
        ObjectNode a = SampleAnswers.answers();
        OtherOptions.HydroResult h = run(a, found(wind(4), river(0.2, 0.02, 9, 0.3))).hydro();
        assertThat(h.status()).isEqualTo(OtherOptions.HydroStatus.SHOWN);
        assertThat(h.powerW()).isCloseTo(810, within(1e-6));
        assertThat(h.kwhYear()).isCloseTo(810 * 8.76, within(1e-6));
        Baseline.Line e = electricity(a);
        assertThat(h.worthAtMost()).isCloseTo(Math.min(h.kwhYear(), e.amountYear()) * e.pricePerKwh(), within(1e-6));
        assertThat(run(a, found(wind(4), river(0.3, 0.4, 2, 3))).hydro().status())
                .isEqualTo(OtherOptions.HydroStatus.NOT_POSSIBLE);
        a.put("river", "cannot");
        assertThat(run(a, found(wind(4), river(0.2, 0.02, 9, 0.3))).hydro().status())
                .isEqualTo(OtherOptions.HydroStatus.NOT_POSSIBLE);
    }

    @Test
    @DisplayName("biogas: 4 cattle; the gas for cooking only (4 people × 200 kWh) at the piped gas price")
    void biogas() {
        ObjectNode a = SampleAnswers.answers();
        a.set("animals", a.arrayNode().add("cattle"));
        a.putObject("animalCounts").put("cattle", 4);
        OtherOptions.BiogasResult g = run(a, found(wind(4), null)).biogas();
        assertThat(g.status()).isEqualTo(OtherOptions.BiogasStatus.SHOWN);
        assertThat(g.manureKgPerDay()).isCloseTo(80, within(1e-6));
        assertThat(g.kwhYear().typical()).isCloseTo(
                Biogas.kwhPerYear(Biogas.manureM3PerDay(Map.of(Biogas.Animal.CATTLE, 4))).typical(), within(1e-6));
        assertThat(g.cookingNeedKwh().typical()).isCloseTo(800, within(1e-6));
        assertThat(g.replaces()).isEqualTo(Baseline.Energy.GAS);
        Baseline.Line gas = Baseline.of(a, "RO", BaselineTest.CLUJ).lines().stream()
                .filter(l -> l.energy() == Baseline.Energy.GAS).findFirst().orElseThrow();
        double used = Math.min(g.kwhYear().typical(), 800);
        assertThat(g.saving().typical()).isCloseTo(used * gas.pricePerKwh(), within(1e-6));
        assertThat(g.price()).isNull(); // the digester is building work: its price is coming soon
        assertThat(g.paybackYears()).isNull();

        ObjectNode few = SampleAnswers.answers();
        few.putObject("animalCounts").put("pigs", 3); // 9 kg a day; one cow (20 kg) is just enough
        assertThat(run(few, null).biogas().status()).isEqualTo(OtherOptions.BiogasStatus.NOT_ENOUGH_MANURE);
        ObjectNode noCook = SampleAnswers.answers();
        noCook.putObject("animalCounts").put("cattle", 4);
        noCook.set("uses", noCook.arrayNode().add("appliances"));
        assertThat(run(noCook, null).biogas().status()).isEqualTo(OtherOptions.BiogasStatus.NO_COOKING);
    }

    @Test
    @DisplayName("cooking with gas: induction, 4 × 200 kWh of gas against 4 × 150 kWh of electricity at the person's prices")
    void cooking() {
        ObjectNode a = SampleAnswers.answers();
        OtherOptions.CookingResult c = run(a, null).cooking();
        assertThat(c.today()).isEqualTo(OtherOptions.Today.GAS);
        assertThat(c.gasKwh().typical()).isCloseTo(800, within(1e-6));
        assertThat(c.electricKwh().typical()).isCloseTo(600, within(1e-6));
        Baseline.Result base = Baseline.of(a, "RO", BaselineTest.CLUJ);
        double gas = base.lines().stream().filter(l -> l.energy() == Baseline.Energy.GAS).findFirst().orElseThrow().pricePerKwh();
        assertThat(c.savingYear()).isCloseTo(800 * gas - 600 * electricity(a).pricePerKwh(), within(1e-6));
        ObjectNode noCook = SampleAnswers.answers();
        noCook.set("uses", noCook.arrayNode().add("appliances"));
        assertThat(run(noCook, null).cooking().status()).isEqualTo(OtherOptions.CookingStatus.NO_COOKING);
    }

    @Test
    @DisplayName("KAN-340: cooking once a day for 4 in Europe: 700 kWh of electricity against 700 × 200 ÷ 150 of gas")
    void cookingByHousehold() {
        ObjectNode a = SampleAnswers.answers();
        a.put("cookOften", "once");
        OtherOptions.CookingResult c = run(a, null).cooking();
        assertThat(c.electricKwh().typical()).isCloseTo(700, within(1e-6));
        assertThat(c.gasKwh().typical()).isCloseTo(700 * 200.0 / 150, within(1e-6));
        a.put("cookOften", "rarely");
        assertThat(run(a, null).cooking().electricKwh().typical()).isCloseTo(250, within(1e-6));
    }

    @Test
    @DisplayName("KAN-340: cooking ticked as new adds its electricity for the solar options; cooking today adds none")
    void newCooking() {
        ObjectNode a = SampleAnswers.answers();
        a.put("cookOften", "once");
        var powers = a.putObject("powers");
        powers.putArray("appliances").add("mains");
        powers.putArray("cooking");
        assertThat(OtherOptions.newCookingKwh(a, "RO")).isCloseTo(700, within(1e-6));
        powers.putArray("cooking").add("pipedGas");
        assertThat(OtherOptions.newCookingKwh(a, "RO")).isZero();
    }

    @Test
    @DisplayName("the wind equipment price, the same for every country, in euros per kW")
    void bands() {
        assertThat(OtherOptions.windBand(CountryTable.Income.LOW).price()).isEqualTo(com.weshape.backend.calc.Range.of(700, 2400));
        assertThat(OtherOptions.region("HU")).isEqualTo(com.weshape.backend.calc.Household.Region.EUROPE);
        assertThat(OtherOptions.region("KE")).isEqualTo(com.weshape.backend.calc.Household.Region.AFRICA_LATAM);
    }

    @Test
    @DisplayName("the page: each part shown or the reason, our estimates marked")
    void page() {
        ObjectNode a = withField();
        a.putObject("animalCounts").put("cattle", 4);
        ReportFormat f = new ReportFormat("RO", UnitSystem.METRIC, "RON");
        ReportFormat usd = new ReportFormat("RO", UnitSystem.METRIC, "USD");
        String html = new OtherOptionsPage(run(a, found(wind(8), river(0.2, 0.02, 9, 0.3))), f, usd).html();
        assertThat(html).contains("Small wind turbine", "Small water turbine", "Biogas from manure", "Cleaner cooking",
                "Typical price (our estimate)", "depends on the site", "induction hob", "coming soon",
                "the digester is building work");
        String none = new OtherOptionsPage(run(SampleAnswers.answers(), found(wind(4), null)), f, usd).html();
        assertThat(none).contains("Not recommended", "Not possible here", "a digester needs at least");
        // Why no turbine on the roof: said every time.
        assertThat(html).contains("A turbine on the roof of the house is not offered");
        assertThat(none).contains("A turbine on the roof of the house is not offered");
    }
}
