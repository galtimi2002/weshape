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
