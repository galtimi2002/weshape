package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.Co2;
import com.weshape.backend.model.UnitSystem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Page 2: what was answered, the baseline and the prices, checked figure by figure. */
@DisplayName("Report page 2: your situation and energy today")
class SituationPageTest {

    static final double[] CLUJ = BaselineTest.CLUJ;
    static final ReportFormat RO = new ReportFormat("RO", UnitSystem.METRIC, "RON");

    /** The page as text: tags out, entities and fixed spaces back to plain characters. */
    static String text(String xhtml) {
        return xhtml.replaceAll("<[^>]+>", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace(' ', ' ').replace(' ', ' ').replaceAll("\\s+", " ");
    }

    static String page(ObjectNode answers, String country, ReportFormat f, double[] climate) {
        return new SituationPage(answers, country, f, Baseline.of(answers, country, climate), climate).html();
    }

    @Test
    @DisplayName("what was answered, in the app's words")
    void situation() {
        List<Situation.Fact> facts = Situation.of(SampleAnswers.answers(), RO);
        assertThat(facts).extracting(Situation.Fact::label).containsExactly("BUILDING", "RENOVATED", "INSULATION",
                "WINDOWS", "ENERGY USED FOR", "ENERGY SOURCES", "POWER CUTS", "FREE SPACE", "KEPT FREE", "OWNERSHIP",
                "PRIORITY");
        assertThat(facts).extracting(fact -> text(fact.value())).containsExactly(
                "House, 2 floors, heated floor area about 120 m², 4 people living there, built 1960–1990, brick",
                "The windows (10–20 years ago)",
                "Walls: thin, up to 5 cm · roof or attic: none · basement: don’t know",
                "Double glazed, older (before 2000)",
                "Lights, phones and appliances, cooking, heating, hot water",
                "Mains electricity, piped gas",
                "A few times a month, usually a few hours; full independence from the grid not wanted",
                "Roof medium, about 60 m², facing south · Balcony or wall small (1–2 m wide)",
                "Back of the roof: there is a chimney",
                "Owned",
                "Lower upfront cost");
    }

    @Test
    @DisplayName("a flat whose floor area was not known: the area is said to be estimated")
    void flatAreaEstimated() {
        var a = SampleAnswers.answers();
        a.put("type", "flat");
        a.put("area", 108);
        assertThat(text(Situation.of(a, RO).get(0).value())).contains("heated floor area about 108 m²")
                .doesNotContain("estimated");
        a.put("flatFloorAreaUnknown", true);
        assertThat(text(Situation.of(a, RO).get(0).value()))
                .contains("heated floor area about 108 m² (estimated from the largest length and width of the flat)");
    }

    @Test
    @DisplayName("not sure about full independence: said so, and planned as staying on the grid")
    void independenceUnsure() {
        var a = SampleAnswers.answers();
        a.remove("independent");
        a.put("independentUnsure", true);
        assertThat(Situation.of(a, RO)).filteredOn(f -> f.label().equals("POWER CUTS")).extracting(f -> text(f.value()))
                .containsExactly("A few times a month, usually a few hours; not sure about full independence from the "
                        + "grid (planned as staying on it)");
    }

    @Test
    @DisplayName("kept free: every reason, a window with its size, and the parts not there")
    void keptFree() {
        ObjectNode a = SampleAnswers.answers();
        a.set("zones", JsonNodeFactory.instance.arrayNode().add("roofBack").add("sideLeft"));
        ObjectNode left = ((ObjectNode) a.get("keeps")).putObject("sideLeft");
        left.putArray("whys").add("window").add("rules");
        left.put("windowW", 1.2).put("windowH", 1.0);
        a.set("missing", JsonNodeFactory.instance.arrayNode().add("backYard"));
        String kept = Situation.of(a, RO).stream().filter(x -> x.label().equals("KEPT FREE")).findFirst().orElseThrow().value();
        assertThat(text(kept)).isEqualTo("Back of the roof: there is a chimney · Left of the house: there is a window, "
                + "1.2 × 1.0 m, rules don’t allow it (e.g. protected building) · Not there: back yard");

        a.put("excludeSomewhere", false);
        assertThat(Situation.of(a, RO)).anyMatch(x -> x.value().equals("Nothing: anywhere is fine"));
    }

    @Test
    @DisplayName("the Cluj house: 4,675 kWh for 6,313 RON and 1,479 m³ for 4,959 RON; 11,272 RON a year")
    void baseline() {
        String t = text(page(SampleAnswers.answers(), "RO", RO, CLUJ));
        double elecCo2 = 4674.7 * Co2.electricity("RO").gPerKwh().typical() / 1000;
        double gasCo2 = 1478.66 * 11.0 * Co2.perKwh(Co2.Fuel.NATURAL_GAS).typical() / 1000;
        assertThat(t).contains("Electricity 4,675 kWh 1.35 RON/kWh 6,313 RON " + RO.whole(elecCo2) + " kg");
        assertThat(t).contains("Piped gas 1,479 m³ ≈ 16,265 kWh 3.35 RON/m³ (0.305 RON/kWh) 4,959 RON "
                + RO.whole(gasCo2) + " kg");
        assertThat(t).contains("Total ≈ 20,940 kWh 11,272 RON");
        assertThat(t).contains("from your bills for January, February and March");
        assertThat(t).contains("about 2,539 heating degree days a year, base 15.5 °C, a cool-temperate climate");
        assertThat(t).contains("Gas: 25% of it is taken as hot water and cooking");
        assertThat(t).contains("Electricity: 80% of it is taken as the same every month");
        assertThat(t).doesNotContain("not available");
    }

    @Test
    @DisplayName("prices: the person's own in the middle, 10% lower and higher around it")
    void prices() {
        String t = text(page(SampleAnswers.answers(), "RO", RO, CLUJ));
        assertThat(t).contains("Electricity (RON/kWh) 1.22 1.35 1.49 Your bills (January, February and March)");
        assertThat(t).contains("Piped gas (RON/kWh) 0.274 0.305 0.335 Your bills (January, February and March)");
    }

    @Test
    @DisplayName("without the climate the page says the three months were taken × 4")
    void noClimate() {
        String t = text(page(SampleAnswers.answers(), "RO", RO, null));
        assertThat(t).contains("Electricity 4,680 kWh").contains("2,600 m³");
        assertThat(t).contains("The climate of this place was not available, so the three months were taken × 4");
    }

    @Test
    @DisplayName("summer gas bills: the heating from the building, said so")
    void summerGas() {
        ObjectNode a = SampleAnswers.answers();
        a.set("months", JsonNodeFactory.instance.arrayNode().add(5).add(6).add(7));
        a.set("gasAmount", JsonNodeFactory.instance.arrayNode().add(30).add(28).add(30));
        a.set("gasPaid", JsonNodeFactory.instance.arrayNode().add(100).add(94).add(100));
        String t = text(page(a, "RO", RO, CLUJ));
        assertThat(t).contains("from your bills for June, July and August");
        assertThat(t).contains("The heating is estimated from the building instead");
    }

    @Test
    @DisplayName("every source: its own unit, the per-unit price, notes for district heat, bottles, wood and the generator")
    void everySource() {
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("district").add("wood").add("pellets")
                .add("gasBottles").add("generator"));
        a.put("firewoodAmount", 8).put("firewoodUnit", "stacked").put("firewoodKind", "hardwood").put("firewoodPrice", 300);
        a.put("pelletsAmount", 120).put("pelletsUnit", "bag").put("pelletsPrice", 25);
        a.put("gasBottlesWinter", 3).put("gasBottlesSummer", 1).put("bottleSize", 11).put("bottleUnit", "kg")
                .put("bottlePrice", 120);
        a.put("districtPerMonth", 400).put("districtWholeYear", false).put("districtHeatAmount", 1.2)
                .put("districtUnit", "gcal");
        String t = text(page(a, "RO", RO, CLUJ));
        assertThat(t).contains("District heating 8.4 Gcal ≈ 9,769 kWh 333 RON per Gcal (0.287 RON/kWh) 2,800 RON");
        assertThat(t).contains("Firewood 8 m³ stacked ≈ 14,400 kWh 300 RON per m³ stacked (0.167 RON/kWh) 2,400 RON");
        assertThat(t).contains("Pellets 120 bags of 15 kg ≈ 9,000 kWh 25 RON per bag of 15 kg (0.333 RON/kWh) 3,000 RON");
        assertThat(t).contains("Gas bottles 21.6 bottles of 11 kg ≈");
        assertThat(t).contains("120 RON per bottle");
        assertThat(t).doesNotContain("Piped gas");
        assertThat(t).contains("District heating: your monthly payment in the heating season: 7 months here.");
        assertThat(t).contains("District heating CO₂ is a general figure, 240 g/kWh (from 50 to 420");
        assertThat(t).contains("The generator’s fuel was not asked");

        a.put("districtNotOnBill", true);
        assertThat(text(page(a, "RO", RO, CLUJ))).contains("District heating Not on your bill 400 RON a month 2,800 RON –")
                .contains("District heat is not on your bill");
    }

    @Test
    @DisplayName("US units: square feet, inches, pounds of CO₂, degree days in °F")
    void usUnits() {
        ObjectNode a = SampleAnswers.answers();
        a.put("unitSystem", "us");
        ReportFormat us = new ReportFormat("US", UnitSystem.US, "USD");
        String t = text(page(a, "US", us, CLUJ));
        assertThat(t).contains("heated floor area about 1,300 sq ft").contains("thin, up to 2 in").contains("about 650 sq ft");
        assertThat(t).contains("$6,313").contains(" lb");
        assertThat(t).contains("about 4,570 heating degree days (°F) a year, base 59.9 °F");
    }

    @Test
    @DisplayName("the generator: litres, its electricity as a range, the energy in the fuel, the note (KAN-216)")
    void generatorKwh() {
        ObjectNode a = SampleAnswers.answers();
        a.set("sources", JsonNodeFactory.instance.arrayNode().add("mains").add("generator"));
        a.put("generatorFuelPerMonth", 250).put("generatorFuelPrice", 7.5).put("generatorFuelPriceUnit", "litre");
        String t = text(page(a, "RO", RO, CLUJ));
        assertThat(t).contains("Generator fuel 400 l of fuel ≈ 520 kWh of electricity (400–640); 3,689 kWh in the fuel");
        assertThat(t).contains("kWh of electricity) 3,000 RON");
        assertThat(t).contains("about 1.0–1.6 kWh a litre");
        assertThat(t).contains("We did not know its fuel, so we took petrol.");
        assertThat(t).contains("Generator electricity (RON/kWh)").contains("Mains electricity, a generator");

        a.put("generatorFuelType", "diesel");
        String d = text(page(a, "RO", RO, CLUJ));
        assertThat(d).contains("400 l of fuel ≈ 880 kWh of electricity (800–960); 3,989 kWh in the fuel");
        assertThat(d).contains("a small diesel generator").doesNotContain("we took petrol");
        assertThat(d).contains("Mains electricity, a diesel generator");
    }
}
