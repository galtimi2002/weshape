package com.weshape.backend.assessment;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.model.UnitSystem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static com.weshape.backend.assessment.AnswersCheck.LOW_ELECTRICITY;
import static org.assertj.core.api.Assertions.assertThat;

/** The same rules as the app's "Next" button: docs in AnswersCheck. */
@DisplayName("Checking a finished assessment")
class AnswersCheckTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private static AnswersCheck.Result check(ObjectNode a) {
        return AnswersCheck.check(a, UnitSystem.METRIC);
    }

    private static ArrayNode list(String... values) {
        ArrayNode n = F.arrayNode();
        for (String v : values) n.add(v);
        return n;
    }

    private static ArrayNode numbers(double... values) {
        ArrayNode n = F.arrayNode();
        for (double v : values) n.add(v);
        return n;
    }

    @Test
    @DisplayName("the sample house passes, with nothing flagged")
    void samplePasses() {
        var r = check(SampleAnswers.answers());
        assertThat(r.errors()).isEmpty();
        assertThat(r.flags()).isEmpty();
    }

    @Test
    @DisplayName("no answers at all, or not an object")
    void noAnswers() {
        assertThat(AnswersCheck.check(null, UnitSystem.METRIC).errors()).containsKey("answers");
        assertThat(AnswersCheck.check(F.arrayNode(), UnitSystem.METRIC).errors()).containsKey("answers");
    }

    @Test
    @DisplayName("an answer missing, an unknown value and a wrong type are all named")
    void faultsAreNamed() {
        var a = SampleAnswers.answers();
        a.remove("priority");
        a.put("ownership", "castle");
        a.put("people", "four");
        var r = check(a);
        assertThat(r.errors()).containsEntry("priority", "missing")
                .containsEntry("ownership", "unknown value")
                .containsEntry("people", "a number from 1 to 30");
    }

    @Test
    @DisplayName("the units in the answers must be the units the report is made in")
    void unitsMatch() {
        assertThat(AnswersCheck.check(SampleAnswers.answers(), UnitSystem.US).errors()).containsKey("unitSystem");
    }

    @Test
    @DisplayName("the place needs coordinates on the globe")
    void place() {
        var a = SampleAnswers.answers();
        ((ObjectNode) a.get("place")).put("lat", 95);
        assertThat(check(a).errors()).containsKey("place.lat");
        a.remove("place");
        assertThat(check(a).errors()).containsEntry("place", "missing");
    }

    @Nested
    @DisplayName("the building")
    class Building {

        @Test
        @DisplayName("with heating: insulation and windows are needed; \"don't know\" is an answer")
        void heating() {
            var a = SampleAnswers.answers();
            a.remove("roofInsulation");
            a.putNull("windows");
            assertThat(check(a).errors()).containsKeys("roofInsulation", "windows");
            assertThat(check(SampleAnswers.answers()).errors()).doesNotContainKey("floorInsulation"); // "unknown"
        }

        @Test
        @DisplayName("a flat's real floor area: optional, 5 to 2,000 m²; \"don't know\" is true or false")
        void flatFloorArea() {
            var a = SampleAnswers.answers();
            a.put("flatFloorAreaM2", 78);
            a.put("flatFloorAreaUnknown", false);
            assertThat(check(a).errors()).doesNotContainKeys("flatFloorAreaM2", "flatFloorAreaUnknown");
            a.put("flatFloorAreaM2", 3);
            a.put("flatFloorAreaUnknown", "yes");
            assertThat(check(a).errors()).containsKeys("flatFloorAreaM2", "flatFloorAreaUnknown");
        }

        @Test
        @DisplayName("no basement: its insulation is not needed; with one (or not said) it is")
        void noCellar() {
            var a = SampleAnswers.answers();
            a.remove("floorInsulation");
            assertThat(check(a).errors()).containsKey("floorInsulation");
            a.put("cellar", true);
            assertThat(check(a).errors()).containsKey("floorInsulation");
            a.put("cellar", false);
            assertThat(check(a).errors()).doesNotContainKey("floorInsulation");
        }

        @Test
        @DisplayName("a balcony drawn on the building needs no size or facing")
        void balconyDrawn() {
            var a = SampleAnswers.answers();
            a.set("spaces", list("roof", "balcony"));
            // The sample gives the balcony's size and facing: without them, and not drawn, both are missing.
            ((ObjectNode) a.get("sizes")).remove("balcony");
            a.remove("balconyFacing");
            assertThat(check(a).errors()).containsKeys("sizes.balcony", "balconyFacing");
            a.set("balconies", F.arrayNode().add(F.objectNode().put("wall", 0).put("along", 0.5).put("level", 1).put("widthM", 3)));
            assertThat(check(a).errors()).doesNotContainKeys("sizes.balcony", "balconyFacing");
        }

        @Test
        @DisplayName("solar panels already on a side of the roof need their size")
        void panelsOnRoof() {
            var a = SampleAnswers.answers();
            a.put("excludeSomewhere", true);
            a.set("zones", list("roofFront"));
            a.set("keeps", F.objectNode().set("roofFront", F.objectNode().set("whys", list("panels"))));
            assertThat(check(a).errors()).containsKeys("keeps.roofFront.panelsW", "keeps.roofFront.panelsH");
            ((ObjectNode) a.get("keeps").get("roofFront")).put("panelsW", 4).put("panelsH", 2);
            assertThat(check(a).errors()).doesNotContainKeys("keeps.roofFront.panelsW", "keeps.roofFront.panelsH");
        }

        @Test
        @DisplayName("a flat: no roof size, and only its walls and balcony are kept free (Gál Timea, 2026-12-05)")
        void flatNoRoof() {
            var a = SampleAnswers.answers();
            a.put("type", "flat");
            a.set("spaces", list("notSure"));
            a.remove("sizes");
            a.remove("facing");
            a.set("sizes", F.objectNode().set("garden", F.objectNode().put("size", "small")));
            a.put("excludeSomewhere", true);
            a.set("zones", list("flatWall", "roofFront"));
            a.remove("keeps");
            var errors = check(a).errors();
            assertThat(errors).doesNotContainKeys("sizes.roof", "facing", "keeps.roofFront");
            assertThat(errors).containsKey("keeps.flatWall");
        }

        @Test
        @DisplayName("without heating and without the roof: no building questions, only the people for cooking")
        void notAsked() {
            var a = SampleAnswers.answers();
            a.set("uses", list("appliances", "cooking"));
            a.set("spaces", list("balcony"));
            a.remove("sizes");
            a.set("sizes", F.objectNode().set("balcony", F.objectNode().put("size", "small")));
            for (String f : new String[] {"type", "area", "floors", "era", "material", "renovations", "wallInsulation", "windows"}) {
                a.remove(f);
            }
            a.put("excludeSomewhere", false);
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("without heating but with the roof: type, age and material for the roof's load, no insulation")
        void forTheRoof() {
            var a = SampleAnswers.answers();
            a.set("uses", list("appliances"));
            a.remove("wallInsulation");
            a.remove("windows");
            assertThat(check(a).errors()).isEmpty();
            a.remove("era");
            assertThat(check(a).errors()).containsKey("era");
        }

        @Test
        @DisplayName("a house needs its floors, a flat does not; the area stays within 10–2,000 m²")
        void floorsAndArea() {
            var a = SampleAnswers.answers();
            a.remove("floors");
            assertThat(check(a).errors()).containsKey("floors");
            a.put("type", "flat");
            a.set("spaces", list("balcony"));
            a.put("excludeSomewhere", false);
            assertThat(check(a).errors()).doesNotContainKey("floors");
            a.put("area", 5);
            assertThat(check(a).errors()).containsKey("area");
        }

        @Test
        @DisplayName("an older building: each renovated part needs how long ago")
        void renovations() {
            var a = SampleAnswers.answers();
            a.set("renovations", list("windows", "roof"));
            assertThat(check(a).errors()).containsKey("renovationAge.roof");
            a.set("renovations", list("none"));
            assertThat(check(a).errors()).isEmpty();
            a.put("era", "from2010");
            a.remove("renovations");
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("hot water needs the number of people, even without heating")
        void people() {
            var a = SampleAnswers.answers();
            a.set("uses", list("hotWater"));
            a.set("spaces", list("balcony"));
            a.put("excludeSomewhere", false);
            a.remove("people");
            assertThat(check(a).errors()).containsKey("people");
        }

        @Test
        @DisplayName("KAN-341: cooking needs the number of people too, from 1 to 30")
        void peopleForCooking() {
            var a = SampleAnswers.answers();
            a.set("uses", list("cooking"));
            a.set("spaces", list("balcony"));
            a.put("excludeSomewhere", false);
            a.remove("people");
            assertThat(check(a).errors()).containsKey("people");
            a.put("people", 31);
            assertThat(check(a).errors()).containsEntry("people", "a number from 1 to 30");
            a.put("people", 30);
            assertThat(check(a).errors()).doesNotContainKey("people");
        }
    }

    @Nested
    @DisplayName("electricity from the grid")
    class Electricity {

        @Test
        @DisplayName("power cuts: how long when there are any; full independence unless cuts are long and most days")
        void cuts() {
            var a = SampleAnswers.answers();
            a.remove("cutLength");
            assertThat(check(a).errors()).containsKey("cutLength");
            a.put("cuts", "never");
            assertThat(check(a).errors()).doesNotContainKey("cutLength");
            a.put("cuts", "mostDays");
            a.put("cutLength", "overDay");
            a.remove("independent");
            assertThat(check(a).errors()).doesNotContainKey("independent");
            a.put("cutLength", "underHour");
            assertThat(check(a).errors()).containsKey("independent");
            // "I don't know" (Gál Timea, 2026-12-04): no yes or no needed then.
            a.put("independentUnsure", true);
            assertThat(check(a).errors()).doesNotContainKeys("independent", "independentUnsure");
            a.put("independentUnsure", "maybe");
            assertThat(check(a).errors()).containsKey("independentUnsure");
        }

        @Test
        @DisplayName("three months, an average or a yearly total; each with what it was paid")
        void modes() {
            var a = SampleAnswers.answers();
            a.set("electricityKwh", numbers(400, 380).add(F.nullNode()));
            assertThat(check(a).errors()).containsKey("electricityKwh[2]");

            a.put("useAverage", true);
            a.put("electricityAverageKwh", 350);
            assertThat(check(a).errors()).containsKey("paidAverage");
            a.put("paidAverage", 470);
            assertThat(check(a).errors()).isEmpty();

            a.put("useYear", true);
            a.put("electricityYearKwh", 4200);
            a.put("paidYear", 5670);
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("under 50 kWh a month is let through and flagged; over 25,000 kWh a month is refused")
        void bounds() {
            var a = SampleAnswers.answers();
            a.set("electricityKwh", numbers(40, 45, 50));
            var r = check(a);
            assertThat(r.errors()).isEmpty();
            assertThat(r.flags()).containsExactly(LOW_ELECTRICITY);

            a.set("electricityKwh", numbers(400, 30_000, 380));
            assertThat(check(a).errors()).containsKey("electricityKwh[1]");
            a.set("electricityKwh", numbers(400, -1, 380));
            assertThat(check(a).errors()).containsKey("electricityKwh[1]");
        }

        @Test
        @DisplayName("a yearly total under 600 kWh is under 50 a month: flagged")
        void yearFlag() {
            var a = SampleAnswers.answers();
            a.put("useYear", true);
            a.put("electricityYearKwh", 500);
            a.put("paidYear", 700);
            assertThat(check(a).flags()).containsExactly(LOW_ELECTRICITY);
        }
    }

    @Test
    @DisplayName("piped gas: amounts and payments for three months or a year; m³ when no unit is given; bounds by unit")
    void gas() {
        var a = SampleAnswers.answers();
        a.remove("gasUnit");
        assertThat(check(a).errors()).isEmpty();
        a.set("gasPaid", numbers(840, 740));
        assertThat(check(a).errors()).containsKey("gasPaid");
        a.put("gasUseYear", true);
        a.put("gasYearAmount", 1350);
        assertThat(check(a).errors()).containsKey("gasYearPaid");
        a.put("gasYearPaid", 4520);
        assertThat(check(a).errors()).isEmpty();
        a.put("gasUnit", "therm");
        a.put("gasYearAmount", 50_000); // over 3,500 therm a month
        assertThat(check(a).errors()).containsKey("gasYearAmount");
    }

    @Nested
    @DisplayName("the other fuels")
    class Fuels {

        @Test
        @DisplayName("firewood: the amount; with some wood also its kind and price")
        void wood() {
            var a = SampleAnswers.answers();
            a.set("sources", list("mains", "wood"));
            a.put("firewoodAmount", 0);
            assertThat(check(a).errors()).isEmpty();
            a.put("firewoodAmount", 8);
            assertThat(check(a).errors()).containsKeys("firewoodKind", "firewoodPrice");
            a.put("firewoodKind", "unknown");
            a.put("firewoodPrice", 300);
            a.put("firewoodUnit", "stacked");
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("bottled gas: how many in a winter and a summer month, how big, the price; in litres also whether that is the bottle or the gas")
        void bottles() {
            var a = SampleAnswers.answers();
            a.set("sources", list("mains", "gasBottles"));
            assertThat(check(a).errors()).containsKeys("gasBottlesWinter", "gasBottlesSummer", "bottleSize", "bottlePrice");
            a.put("gasBottlesWinter", 2).put("gasBottlesSummer", 1);
            a.put("bottleSize", 26).put("bottlePrice", 120);
            assertThat(check(a).errors()).isEmpty(); // kg when no unit is given
            a.put("bottleUnit", "litre");
            assertThat(check(a).errors()).containsKey("bottleLitres");
            a.put("bottleLitres", "bottle");
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("pellets need the amount and price; district heat the payment, whether all year, and the heat unless the bill does not show it")
        void pelletsAndDistrict() {
            var a = SampleAnswers.answers();
            a.set("sources", list("mains", "pellets", "district"));
            assertThat(check(a).errors()).containsKeys("pelletsAmount", "districtPerMonth", "districtWholeYear", "districtHeatAmount");
            a.put("pelletsAmount", 120);
            assertThat(check(a).errors()).containsKey("pelletsPrice");
            a.put("pelletsPrice", 25);
            a.put("districtPerMonth", 300).put("districtWholeYear", false);
            a.put("districtNotOnBill", true);
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("no energy source picked")
        void noSource() {
            var a = SampleAnswers.answers();
            a.set("sources", F.arrayNode());
            assertThat(check(a).errors()).containsEntry("sources", "missing");
        }
    }

    @Test
    @DisplayName("free places: each needs a size or its exact area, the roof and the balcony their facing; \"not sure\" asks roof and garden")
    void sizes() {
        var a = SampleAnswers.answers();
        ((ObjectNode) a.get("sizes")).remove("balcony");
        assertThat(check(a).errors()).containsKey("sizes.balcony");
        ((ObjectNode) a.get("sizes")).set("balcony", F.objectNode().put("m2", 4.5));
        assertThat(check(a).errors()).isEmpty();
        a.remove("facing");
        assertThat(check(a).errors()).containsKey("facing");
        a.remove("balconyFacing");
        assertThat(check(a).errors()).containsKey("balconyFacing");
        a.put("balconyFacing", "eastWest");

        a.put("facing", "south");
        a.set("spaces", list("notSure"));
        assertThat(check(a).errors()).containsKey("sizes.garden");
    }

    @Test
    @DisplayName("a roof drawn in the 3D step needs neither a size nor a facing; without a drawing both are asked again")
    void drawnRoof() {
        var a = SampleAnswers.answers();
        ((ObjectNode) a.get("sizes")).remove("roof");
        a.remove("facing");
        ArrayNode outline = F.arrayNode();
        for (double[] c : new double[][]{{23.5865, 46.7295}, {23.5867, 46.7295}, {23.5867, 46.7296}, {23.5865, 46.7296}}) {
            outline.add(F.arrayNode().add(c[0]).add(c[1]));
        }
        a.set("around", F.arrayNode().add(F.objectNode().put("id", "b1").put("main", true).set("outline", outline)));
        assertThat(check(a).errors()).doesNotContainKeys("sizes.roof", "facing");

        a.put("noPlot", true);
        assertThat(check(a).errors()).containsKeys("sizes.roof", "facing");
    }

    @Test
    @DisplayName("the new roof shapes: a Dutch gable has four roof parts to keep free, a gambrel two; an unknown shape is named")
    void roofShapes() {
        var a = SampleAnswers.answers();
        a.set("zones", list("roofLeft"));
        a.put("roofShape", "dutchGable");
        assertThat(check(a).errors()).containsKey("keeps.roofLeft");
        a.put("roofShape", "gambrel");
        assertThat(check(a).errors()).doesNotContainKey("keeps.roofLeft").doesNotContainKey("roofShape");
        a.put("roofShape", "dome");
        assertThat(check(a).errors()).containsEntry("roofShape", "unknown value");
    }

    @Test
    @DisplayName("the map's questions are not required, but complete when answered")
    void followUps() {
        var a = SampleAnswers.answers();
        a.set("animals", list("few", "crops"));
        assertThat(check(a).errors()).containsKeys("animalCounts", "cropArea", "cropUnit");
        a.set("animalCounts", F.objectNode().put("pigs", 3));
        a.set("cropArea", F.objectNode().put("wheatBarley", 1.5));
        a.put("cropUnit", "hectare");
        a.put("river", "notSure");
        assertThat(check(a).errors()).isEmpty();
        a.put("wind", "hurricane");
        assertThat(check(a).errors()).containsEntry("wind", "unknown value");
    }

    @Nested
    @DisplayName("parts kept free")
    class KeptFree {

        @Test
        @DisplayName("each part kept free needs at least one reason; a window also its size")
        void reasons() {
            var a = SampleAnswers.answers();
            ((ObjectNode) a.get("keeps").get("roofBack")).set("whys", F.arrayNode());
            assertThat(check(a).errors()).containsKey("keeps.roofBack.whys");
            ((ObjectNode) a.get("keeps").get("roofBack")).set("whys", list("window"));
            assertThat(check(a).errors()).containsKeys("keeps.roofBack.windowW", "keeps.roofBack.windowH");
            ((ObjectNode) a.get("keeps").get("roofBack")).put("windowW", 1).put("windowH", 1.2);
            assertThat(check(a).errors()).isEmpty();
        }

        @Test
        @DisplayName("a yard part counts only where there is a yard; \"no\" needs nothing more")
        void yard() {
            var a = SampleAnswers.answers();
            a.set("zones", list("roofBack", "frontYard")); // a roof and a balcony: no yard
            assertThat(check(a).errors()).isEmpty();
            a.set("spaces", list("roof", "land"));
            ((ObjectNode) a.get("sizes")).set("land", F.objectNode().put("size", "large"));
            assertThat(check(a).errors()).containsKey("keeps.frontYard");

            a.put("excludeSomewhere", false);
            assertThat(check(a).errors()).isEmpty();
            a.remove("excludeSomewhere");
            assertThat(check(a).errors()).containsEntry("excludeSomewhere", "missing");
        }
    }

    @Test
    @DisplayName("something new on the plot: where, what, and how big (or how tall, for trees)")
    void newThing() {
        var a = SampleAnswers.answers();
        a.put("newThing", true);
        assertThat(check(a).errors()).containsKeys("newLat", "newLon", "newKind");
        a.put("newLat", 46.7713).put("newLon", 23.5899).put("newKind", "building");
        assertThat(check(a).errors()).containsKeys("newUsable", "newSize");
        a.put("newUsable", "unsure").put("newAreaM2", 18.5);
        assertThat(check(a).errors()).isEmpty();
        a.put("newKind", "trees");
        assertThat(check(a).errors()).containsKey("newTreeHeight");
        a.put("newTreeHeight", "tall");
        assertThat(check(a).errors()).isEmpty();
    }

    @Test
    @DisplayName("several things marked: each checked on its own, a building with its floors, a tree with its height")
    void things() {
        var a = SampleAnswers.answers();
        a.put("newThing", true);
        var things = a.putArray("things");
        assertThat(check(a).errors()).containsKey("things");
        things.addObject().put("newLat", 46.7713).put("newLon", 23.5899).put("newKind", "tree").put("newTreeHeight", "veryTall");
        things.addObject().put("newLat", 46.7714).put("newLon", 23.5899).put("newKind", "building")
                .put("newSize", "small").put("newUsable", "yes");
        assertThat(check(a).errors()).containsKey("things[1].newHeightM").doesNotContainKey("things[0].newTreeHeight");
        ((com.fasterxml.jackson.databind.node.ObjectNode) things.get(1)).put("newHeightM", 6.5);
        things.addObject().put("newKind", "pool");
        assertThat(check(a).errors()).containsKeys("things[2].newLat", "things[2].newSize");
        things.remove(2);
        assertThat(check(a).errors()).isEmpty();
        // A row of trees: its height band.
        things.addObject().put("newLat", 46.7715).put("newLon", 23.5899).put("newKind", "treeRow");
        assertThat(check(a).errors()).containsKey("things[2].newTreeHeight");
        ((com.fasterxml.jackson.databind.node.ObjectNode) things.get(2)).put("newTreeHeight", "tall");
        assertThat(check(a).errors()).isEmpty();
    }

    @Test
    void buildingsAround() {
        var a = SampleAnswers.answers();
        var around = a.putArray("around");
        around.addObject().put("id", "home").put("main", true).put("heightM", 8.4).put("from", "map");
        around.addObject().put("id", "n1").put("floors", 4).put("heightM", 16).put("from", "person");
        assertThat(check(a).errors()).isEmpty();
        around.addObject().put("heightM", -2).put("from", "guess");
        ((com.fasterxml.jackson.databind.node.ObjectNode) around.get(2)).put("floors", 0);
        assertThat(check(a).errors()).containsKeys("around[2].id", "around[2].heightM", "around[2].from", "around[2].floors");
        around.remove(2);
        a.put("around", "lots");
        assertThat(check(a).errors()).containsKey("around");
    }

    @Test
    void plot() {
        var a = SampleAnswers.answers();
        var plot = a.putArray("plot");
        plot.addArray().add(46.7710).add(23.5890);
        plot.addArray().add(46.7710).add(23.5895);
        plot.addArray().add(46.7714).add(23.5895);
        a.put("noPlot", false);
        assertThat(check(a).errors()).isEmpty();
        plot.addArray().add(146.0).add(23.5890);
        assertThat(check(a).errors()).containsKey("plot[3][0]");
        plot.remove(3);
        plot.remove(2);
        assertThat(check(a).errors()).containsKey("plot");
        a.remove("plot");
        a.put("noPlot", "yes");
        assertThat(check(a).errors()).containsKey("noPlot");
    }

    @Test
    void homeIn3d() {
        var a = SampleAnswers.answers();
        a.put("roofPitch", "steep");
        var things = a.putArray("roofThings");
        things.addObject().put("kind", "chimney").put("x", 1.2).put("y", -3.4);
        var balconies = a.putArray("balconies");
        balconies.addObject().put("wall", 2).put("along", 0.5).put("level", 2).put("widthM", 3.0);
        assertThat(check(a).errors()).isEmpty();
        a.put("roofPitch", "vertical");
        things.addObject().put("kind", "pool").put("x", 1.0);
        balconies.addObject().put("wall", 1).put("along", 1.5).put("level", 0).put("widthM", 3.0);
        assertThat(check(a).errors()).containsKeys("roofPitch", "roofThings[1].kind", "roofThings[1].y",
                "balconies[1].along", "balconies[1].level");
    }

    @Test
    void flatInABlock() {
        var a = SampleAnswers.answers();
        a.put("noPlot", true);
        var flat = a.putObject("flatSpot").put("wall", 1).put("along", 0.3).put("level", 4).put("widthM", 8).put("depthM", 10);
        var windows = flat.putArray("windows");
        windows.addObject().put("s", 3.5).put("z", 1.5).put("w", 1.2).put("h", 1.4);
        windows.addObject().put("s", 7.2).put("z", 1.2).put("w", 0.5).put("h", 2.0);
        a.put("flatFloor", 3);
        a.put("yardShare", "own");
        a.putObject("yard").put("x", 3.0).put("y", -12.0).put("widthM", 5).put("lengthM", 10);
        assertThat(check(a).errors()).isEmpty();
        a.put("yardShare", "maybe");
        ((ObjectNode) a.get("flatSpot")).put("level", 0);
        windows.addObject().put("s", 9.0).put("w", 1.0);
        assertThat(check(a).errors()).containsKeys("yardShare", "flatSpot.level", "flatSpot.windows[2].z", "flatSpot.windows[2].h");
    }
}
