package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.calc.RoofPlanes;
import com.weshape.backend.model.UnitSystem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("The roof drawn in the app's 3D step")
class DrawnRoofTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    /** The Cluj sample with their building from the map: 10 m east–west × 6 m north–south. */
    private static ObjectNode withBuilding(String mapRoof) {
        ObjectNode a = SampleAnswers.answers();
        double lat = 46.7295, lon = 23.5865, k = Math.cos(Math.toRadians(lat));
        ArrayNode outline = F.arrayNode();
        for (double[] c : new double[][]{{-5, -3}, {5, -3}, {5, 3}, {-5, 3}}) {
            outline.add(F.arrayNode().add(lon + c[0] / (111_195 * k)).add(lat + c[1] / 111_195));
        }
        ObjectNode main = F.objectNode().put("id", "b1").put("main", true);
        main.set("outline", outline);
        if (mapRoof != null) main.put("roofShape", mapRoof);
        a.set("around", F.arrayNode().add(main));
        a.remove("roofShape");
        return a;
    }

    @Test
    @DisplayName("the map's roof shape when the person picked none: a gambrel stays a gambrel, a pyramid is hipped")
    void fromTheMap() {
        assertThat(DrawnRoof.of(withBuilding("gambrel")).shape()).isEqualTo("gambrel");
        assertThat(DrawnRoof.of(withBuilding("pyramidal")).shape()).isEqualTo("hip");
        assertThat(DrawnRoof.of(withBuilding(null)).shape()).isEqualTo("gable");
    }

    @Test
    @DisplayName("the person's pick wins over the map's; a Dutch gable has four planes")
    void personPicks() {
        ObjectNode a = withBuilding("gabled");
        a.put("roofShape", "dutchGable");
        RoofPlanes.Roof r = DrawnRoof.of(a);
        assertThat(r.shape()).isEqualTo("dutchGable");
        assertThat(r.planes()).hasSize(4);
        assertThat(r.footprintM2()).isCloseTo(60, within(0.5));
    }

    @Test
    @DisplayName("no drawing in a block of flats or without their building")
    void noDrawing() {
        ObjectNode a = withBuilding("gabled");
        a.put("noPlot", true);
        assertThat(DrawnRoof.of(a)).isNull();
        assertThat(DrawnRoof.of(SampleAnswers.answers())).isNull();
    }

    @Test
    @DisplayName("\"Your situation\": the garden's free part drawn on the plot, or all of it free")
    void gardenFree() {
        ObjectNode a = SampleAnswers.answers();
        a.set("spaces", F.arrayNode().add("garden"));
        a.set("sizes", F.objectNode().set("garden", F.objectNode().put("m2", 300)));
        a.put("gardenFree", "part");
        assertThat(free(a)).isEqualTo("Garden or yard: about 300\u00a0m² free, drawn on the plot");
        a.put("gardenFree", "all");
        assertThat(free(a)).isEqualTo("Garden or yard about 300\u00a0m² (the plot less the house), all of it free");
        a.remove("gardenFree");
        assertThat(free(a)).isEqualTo("Garden or yard about 300\u00a0m²");
    }

    private static String free(ObjectNode a) {
        return Situation.of(a, new ReportFormat("RO", UnitSystem.METRIC, "RON")).stream()
                .filter(f -> f.label().equals("FREE SPACE")).map(Situation.Fact::value).findFirst().orElse("");
    }

    @Test
    @DisplayName("\"Your situation\" says the roof as drawn, not the sizes and the compass")
    void situation() {
        ObjectNode a = withBuilding("gambrel");
        a.set("spaces", F.arrayNode().add("roof"));
        String free = Situation.of(a, new ReportFormat("RO", UnitSystem.METRIC, "RON")).stream()
                .filter(f -> f.label().equals("FREE SPACE")).map(Situation.Fact::value).findFirst().orElse("");
        assertThat(free).startsWith("Roof as drawn: gambrel").doesNotContain("facing");
    }
}
