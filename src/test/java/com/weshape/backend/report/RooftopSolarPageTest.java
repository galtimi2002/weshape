package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.prices.InstalledPriceTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The rooftop solar page as text: the figures of RooftopSolar, said plainly, with how they were found. */
@DisplayName("Report: the rooftop solar page")
class RooftopSolarPageTest {

    static final ReportFormat RO = RooftopSolarTest.RO;
    static final ReportFormat USD = new ReportFormat("RO", UnitSystem.METRIC, "USD");
    static final double[] MONTHS = {45, 65, 100, 125, 140, 145, 155, 145, 115, 90, 55, 40};

    static String page(ObjectNode a, double[] months) {
        RooftopSolar.Result r = RooftopSolarTest.run(a);
        return SituationPageTest.text(new RooftopSolarPage(r, RO, USD, months, InstalledPriceTest.T).html());
    }

    @Test
    @DisplayName("the two sizes side by side, with price, use at home, left over, payback and the inverter")
    void sizes() {
        RooftopSolar.Result r = RooftopSolarTest.run(SampleAnswers.answers());
        String t = page(SampleAnswers.answers(), MONTHS);
        assertThat(t).contains("Small system: what you use in the day").contains("Larger system: a year’s electricity");
        assertThat(t).contains("Size 1.3 kWp, about 3 panels 3.8 kWp, about 8 panels");
        RooftopSolar.Variant small = r.variants().get(0);
        assertThat(t).contains("Typical price for this size " + RO.moneyRange(small.price().low(), small.price().high()).replace(' ', ' '));
        assertThat(t).contains("Made a year 1,586 kWh 4,636 kWh");
        assertThat(t).contains("Left over for you about " + RO.whole(small.leftOverKwh().typical()) + " kWh a year");
        assertThat(t).contains("Bought again in year 12 the inverter, about");
        assertThat(t).contains("Larger system with a battery").contains("Battery none none 11.5 kWh (sized for your power cuts)");
        assertThat(t).contains("In a power cut off: panels alone stop when the grid is down");
        assertThat(t).contains("keeps the fridge, lights and router on for about 25–50 hours");
        assertThat(t).contains("Pays back in about " + RO.whole(small.paybackYears().typical()) + " years");
    }

    @Test
    @DisplayName("the roof and what was taken off; the notes say where every figure comes from")
    void notes() {
        String t = page(SampleAnswers.answers(), MONTHS);
        assertThat(t).contains("Roof about 60 m²: the half facing that way, about 30 m²");
        assertThat(t).contains("A chimney (the back of the roof): 2 m² left out");
        assertThat(t).contains("European shops in November 2026").contains("Installation is not included");
        assertThat(t).contains("per watt of panels, multiplied by the size of your system")
                .contains("not a guaranteed price for one product");
        assertThat(t).contains("Converted at 1 € = ");
        assertThat(t).contains("measured in 144 homes (European Commission JRC, 2014)");
        assertThat(t).contains("rising 3% a year: an assumption");
        assertThat(t).contains("bought once more in year 12");
        assertThat(t).contains("Upkeep, not counted in the money");
    }

    @Test
    @DisplayName("the monthly chart: PVGIS shares of the year's yield, for each size")
    void chart() {
        String t = page(SampleAnswers.answers(), MONTHS);
        // July: 155 of 1,220 at the best tilt; this roof makes 1,220 a kWp; × 1.3 and × 3.8 kWp.
        assertThat(t).contains("Jul " + RO.whole(155 * 1.3) + " · " + RO.whole(155 * 3.8));
        assertThat(page(SampleAnswers.answers(), null)).doesNotContain("Electricity made each month");
    }

    @Test
    @DisplayName("not shown: says why, in one line")
    void notShown() {
        ObjectNode a = SampleAnswers.answers();
        a.put("ownership", "rent");
        assertThat(page(a, MONTHS)).contains("panels on the roof need the owner’s agreement").doesNotContain("Two sizes");
    }

    @Test
    @DisplayName("shade: what is lost, what causes it, and month by month; the winter months make less")
    void shade() {
        RooftopSolar.Result r = RooftopSolar.of(RooftopSolarTest.shaded(), RO, "RO", "RON", 46.77, RooftopSolarTest.KWH,
                RooftopSolarTest.PRICE, RooftopSolarTest.PVOUT, InstalledPriceTest.T, null, MONTHS);
        String t = SituationPageTest.text(new RooftopSolarPage(r, RO, USD, MONTHS, InstalledPriceTest.T).html());
        assertThat(t).contains("Shade from what is around").contains("is lost to shade").contains("building 1")
                .contains("to the south").contains("Each month: the share of the direct sunlight");
        String none = page(RooftopSolarTest.drawn(10, 6), MONTHS);
        assertThat(none).contains("Shade from what is around").contains("no shade from the buildings and trees");
        assertThat(page(SampleAnswers.answers(), MONTHS)).doesNotContain("Shade from what is around");
    }

    @Test
    @DisplayName("with a generator, the saving's price is said to be mains and generator averaged (KAN-216)")
    void generatorPrice() {
        RooftopSolar.Result r = RooftopSolarTest.run(SampleAnswers.answers());
        String mains = SituationPageTest.text(new RooftopSolarPage(r, RO, USD, MONTHS, InstalledPriceTest.T).html());
        String both = SituationPageTest.text(new RooftopSolarPage(r, RO, USD, MONTHS, InstalledPriceTest.T, true).html());
        assertThat(mains).contains("/kWh, from your bills)").doesNotContain("mains and generator");
        assertThat(both).contains("the average price of your mains and generator electricity (")
                .contains("/kWh, by how many kWh each gives)").doesNotContain("from your bills)");
    }
}
