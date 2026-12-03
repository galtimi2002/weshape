package com.weshape.backend.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.weshape.backend.calc.Scoring;
import com.weshape.backend.protect.ProtectedData;
import com.weshape.backend.protect.ProtectedData.Area;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Protected areas in the report")
class ProtectionTest {

    private static final Area NATURA = new Area("Dealurile Clujului", "ROSCI0001", ProtectedData.Source.NATURA_2000,
            true, true, 0);
    private static final Area NEAR = new Area("Retezat", "RO1", ProtectedData.Source.NATIONAL, true, false, 610);
    private static final Area LANDSCAPE = new Area("Parcul Natural", "RO2", ProtectedData.Source.NATIONAL, false, true, 0);

    /** A ranking with a water turbine and a ground-source heat pump waiting for a price, and a balcony panel. */
    private static Ranking.Result ranking() {
        return new Ranking.Result(Scoring.Priority.UPFRONT, Map.of(), List.of(), List.of(),
                List.of(new Ranking.Left("Balcony solar", "saves under 10% of your bills")),
                List.of(new Ranking.Left(Protection.HYDRO_NAME, "the price depends on the site"),
                        new Ranking.Left(Protection.GROUND_NAME, "the boreholes are building work")),
                1000, 2000, List.of());
    }

    @Test
    @DisplayName("the names are the ones the ranking and the heat pump page use")
    void names() {
        assertThat(Protection.CONCERNED).containsKey(Ranking.WIND_NAME);
        assertThat(Protection.GROUND_NAME).isEqualTo(HeatPumpPage.title(new HeatPumpOption.Variant(
                com.weshape.backend.calc.HeatPump.Kind.GROUND, null, null, null, 0, null, null, null, 0, 0)));
    }

    @Test
    @DisplayName("inside a strict protected area: the options are left out of the ranking and named near the end")
    void strictInside() {
        var check = new ProtectedData.Check(List.of(NATURA), List.of(), true);
        Protection.Effect e = Protection.apply(ranking(), check, false);
        assertThat(e.ranking().needsPrice()).isEmpty();
        assertThat(e.ranking().notRecommended()).extracting(Ranking.Left::name).containsExactly("Balcony solar");
        assertThat(e.left()).extracting(Protection.Out::option)
                .containsExactlyInAnyOrder(Protection.HYDRO_NAME, Protection.GROUND_NAME);
        assertThat(e.rankingNote()).isEmpty();
        String page = e.page();
        assertThat(page).contains("Left out because of a protected area")
                .contains("inside the Natura 2000 site “Dealurile Clujului” (ROSCI0001)")
                .contains("a small water turbine is usually not permitted")
                .contains("Before drilling for a ground-source heat pump")
                .contains("European Environment Agency")
                .doesNotContain("OpenStreetMap");
    }

    @Test
    @DisplayName("within 1 km: the options stay ranked, with a warning under the ranking")
    void near() {
        var check = new ProtectedData.Check(List.of(), List.of(NEAR), true);
        Protection.Effect e = Protection.apply(ranking(), check, false);
        assertThat(e.ranking().needsPrice()).hasSize(2);
        assertThat(e.left()).isEmpty();
        assertThat(e.rankingNote()).contains("Close to a protected area").contains("600 m from the nationally protected area “Retezat”");
        assertThat(e.page()).contains("In the ranking, but close to a protected area");
    }

    @Test
    @DisplayName("inside a landscape protection only: a warning, not left out")
    void landscape() {
        var check = new ProtectedData.Check(List.of(LANDSCAPE), List.of(), false);
        Protection.Effect e = Protection.apply(ranking(), check, false);
        assertThat(e.left()).isEmpty();
        assertThat(e.rankingNote()).contains("inside the landscape protection area “Parcul Natural”");
        assertThat(e.page()).contains("OpenStreetMap").contains("may miss areas");
    }

    @Test
    @DisplayName("nothing found, not checked, or the data unreadable")
    void otherCases() {
        Protection.Effect none = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(), true), false);
        assertThat(none.page()).contains("We found no protected area");
        assertThat(Protection.apply(ranking(), null, false).page()).isNull();
        assertThat(Protection.apply(ranking(), null, true).page()).contains("could not be checked")
                .contains("Before drilling").doesNotContain("Checked against");
        Ranking.Result solarOnly = new Ranking.Result(Scoring.Priority.UPFRONT, Map.of(), List.of(), List.of(),
                List.of(), List.of(), 1000, 2000, List.of());
        assertThat(Protection.apply(solarOnly, new ProtectedData.Check(List.of(NATURA), List.of(), true), false).page())
                .isNull();
    }

    @Test
    @DisplayName("built without the EEA data: the page names only OpenStreetMap and says it may miss areas")
    void withoutEea() {
        Area osm = new Area("Rezervația din hartă", "", ProtectedData.Source.OPENSTREETMAP, true, false, 400);
        String page = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(osm), false, false), false)
                .page();
        assertThat(page).contains("OpenStreetMap").contains("may miss protected areas")
                .doesNotContain("European Environment Agency (CC BY 4.0)");
        String withEea = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(), true), false).page();
        assertThat(withEea).contains("European Environment Agency (CC BY 4.0)").doesNotContain("OpenStreetMap");
    }

    @Test
    @DisplayName("where the map may be incomplete: a box tells to ask the environmental authority; not where it is complete")
    void askTheAuthority() {
        String incomplete = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(), false), false)
                .page();
        assertThat(incomplete).contains("Ask the environmental authority").contains("may be incomplete")
                .contains("before you plan a water turbine, a wind turbine, a borehole or a biogas plant");
        String complete = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(), true), false).page();
        assertThat(complete).doesNotContain("Ask the environmental authority");
    }

    @Test
    @DisplayName("USA with PAD-US: the page names PAD-US as the source, and the check is complete (no 'ask' box)")
    void padUs() {
        Area forest = new Area("Stanislaus National Forest", "", ProtectedData.Source.COUNTRY, false, true, 0);
        String page = Protection.apply(ranking(), new ProtectedData.Check(List.of(forest), List.of(), true, true,
                ProtectedData.NATIONALS.get(0).source()), false).page();
        assertThat(page).contains("Checked against: Protected Areas Database of the United States (PAD-US) 4.1")
                .contains("partly protected public land")
                .doesNotContain("OpenStreetMap").doesNotContain("Ask the environmental authority");
    }

    @Test
    @DisplayName("the EEA source line names the versions the build used")
    void eeaVersions() {
        String label = "Natura 2000 (end 2025) and Nationally designated areas (2026-2027, version 25), "
                + "European Environment Agency (CC BY 4.0)";
        String page = Protection.apply(ranking(), new ProtectedData.Check(List.of(), List.of(), true, true, null, label),
                false).page();
        assertThat(page).contains("Checked against: " + label);
    }
}
