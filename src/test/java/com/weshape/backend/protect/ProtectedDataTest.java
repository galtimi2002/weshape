package com.weshape.backend.protect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.weshape.backend.wind.FileRangeSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Protected areas")
class ProtectedDataTest {

    @TempDir Path dir;
    private ProtectedData data;

    @BeforeEach
    void setUp() throws Exception {
        TestAreaWriter.write(dir, List.of(
                // A Natura 2000 site east of Cluj.
                TestAreaWriter.Area.box(46.70, 23.60, 46.80, 23.70,
                        Map.of("n", "Dealurile Clujului", "c", "ROSCI0001", "src", 0.0, "s", 2.0)),
                // An OpenStreetMap reserve west of it.
                TestAreaWriter.Area.box(46.75, 23.40, 46.76, 23.41,
                        Map.of("n", "Rezervația din hartă", "c", "", "src", 2.0, "s", 2.0)),
                // A landscape protection (IUCN V) to the north-west.
                TestAreaWriter.Area.box(47.00, 23.00, 47.10, 23.10,
                        Map.of("n", "Parcul Natural", "c", "RO123", "src", 1.0, "s", 1.0)),
                // An area with a hole.
                new TestAreaWriter.Area(List.of(
                        new double[][] {{46.20, 23.20}, {46.20, 23.30}, {46.30, 23.30}, {46.30, 23.20}},
                        new double[][] {{46.24, 23.24}, {46.26, 23.24}, {46.26, 23.26}, {46.24, 23.26}}),
                        Map.of("n", "Inel", "c", "ROSPA0002", "src", 0.0, "s", 2.0)),
                // An area starting just east of the line between z10 tiles 578 and 579 (lon 23.5547).
                TestAreaWriter.Area.box(46.50, 23.56, 46.60, 23.62,
                        Map.of("n", "La margine", "c", "ROSCI0003", "src", 0.0, "s", 2.0))));
        data = new ProtectedData(new FileRangeSource(dir), "protected/tiles/");
    }

    @Test
    @DisplayName("a home inside a Natura 2000 site: inside, strict, with its name and code")
    void inside() {
        assertThat(data.available()).isTrue();
        ProtectedData.Check c = data.check(46.75, 23.65, "RO");
        assertThat(c.complete()).isTrue();
        assertThat(c.inside()).singleElement().satisfies(a -> {
            assertThat(a.name()).isEqualTo("Dealurile Clujului");
            assertThat(a.code()).isEqualTo("ROSCI0001");
            assertThat(a.source()).isEqualTo(ProtectedData.Source.NATURA_2000);
            assertThat(a.strict()).isTrue();
            assertThat(a.distanceM()).isZero();
        });
        assertThat(c.strictInside()).isNotNull();
    }

    @Test
    @DisplayName("about 530 m outside: near, with the distance; 3.8 km outside: nothing")
    void near() {
        ProtectedData.Check c = data.check(46.75, 23.593, "RO");
        assertThat(c.inside()).isEmpty();
        assertThat(c.near()).singleElement().satisfies(a -> assertThat(a.distanceM()).isBetween(480, 580));
        assertThat(c.strictInside()).isNull();
        ProtectedData.Check far = data.check(46.75, 23.55, "RO");
        assertThat(far.inside()).isEmpty();
        assertThat(far.near()).isEmpty();
    }

    @Test
    @DisplayName("finds an area in the next tile when the home is near a tile edge")
    void acrossTiles() {
        ProtectedData.Check c = data.check(46.55, 23.552, "RO");
        assertThat(c.near()).singleElement().satisfies(a -> {
            assertThat(a.name()).isEqualTo("La margine");
            assertThat(a.distanceM()).isBetween(560, 670);
        });
    }

    @Test
    @DisplayName("in a country the EEA covers, OpenStreetMap is not used; elsewhere it is, and the check may be incomplete")
    void sources() {
        assertThat(data.check(46.755, 23.405, "RO").inside()).isEmpty();
        ProtectedData.Check outside = data.check(46.755, 23.405, "UA");
        assertThat(outside.complete()).isFalse();
        assertThat(outside.inside()).singleElement().satisfies(a -> {
            assertThat(a.source()).isEqualTo(ProtectedData.Source.OPENSTREETMAP);
            assertThat(a.name()).isEqualTo("Rezervația din hartă");
        });
    }

    @Test
    @DisplayName("built without the EEA data: OpenStreetMap counts in Romania too, and the check may be incomplete")
    void withoutEea(@TempDir Path osmOnly) throws Exception {
        TestAreaWriter.write(osmOnly, List.of(TestAreaWriter.Area.box(46.75, 23.40, 46.76, 23.41,
                Map.of("n", "Rezervația din hartă", "c", "", "src", 2.0, "s", 2.0))), false);
        ProtectedData osm = new ProtectedData(new FileRangeSource(osmOnly), "protected/tiles/");
        ProtectedData.Check c = osm.check(46.755, 23.405, "RO");
        assertThat(c.eea()).isFalse();
        assertThat(c.complete()).isFalse();
        assertThat(c.inside()).singleElement().satisfies(a -> {
            assertThat(a.source()).isEqualTo(ProtectedData.Source.OPENSTREETMAP);
            assertThat(a.strict()).isTrue();
        });
        assertThat(data.check(46.755, 23.405, "RO").eea()).isTrue();
    }

    @Test
    @DisplayName("USA with PAD-US: only PAD-US counts, GAP 1-2 strict, GAP 3 a warning, the check is complete")
    void padUs(@TempDir Path us) throws Exception {
        TestAreaWriter.write(us, List.of(
                // Yosemite-like strict area (GAP 2).
                TestAreaWriter.Area.box(37.70, -119.70, 37.80, -119.60,
                        Map.of("n", "Yosemite National Park", "c", "", "src", 3.0, "s", 2.0)),
                // A national forest (GAP 3).
                TestAreaWriter.Area.box(38.00, -120.00, 38.10, -119.90,
                        Map.of("n", "Stanislaus National Forest", "c", "", "src", 3.0, "s", 1.0)),
                // An OpenStreetMap area that PAD-US does not have: not used in the USA.
                TestAreaWriter.Area.box(38.30, -120.30, 38.31, -120.29,
                        Map.of("n", "Map only", "c", "", "src", 2.0, "s", 2.0))), true, List.of("US"));
        ProtectedData padus = new ProtectedData(new FileRangeSource(us), "protected/tiles/");
        ProtectedData.Check park = padus.check(37.75, -119.65, "US");
        assertThat(park.complete()).isTrue();
        assertThat(park.national()).contains("PAD-US");
        assertThat(park.inside()).singleElement().satisfies(a -> {
            assertThat(a.source()).isEqualTo(ProtectedData.Source.COUNTRY);
            assertThat(a.strict()).isTrue();
        });
        ProtectedData.Check forest = padus.check(38.05, -119.95, "US");
        assertThat(forest.inside()).singleElement().satisfies(a -> assertThat(a.strict()).isFalse());
        assertThat(forest.strictInside()).isNull();
        assertThat(padus.check(38.305, -120.295, "US").inside()).isEmpty();
    }

    @Test
    @DisplayName("Canada and Australia: their own official data counts, not the other country's or OpenStreetMap")
    void canadaAndAustralia(@TempDir Path both) throws Exception {
        TestAreaWriter.write(both, List.of(
                TestAreaWriter.Area.box(51.10, -115.70, 51.20, -115.60,
                        Map.of("n", "Banff National Park", "c", "", "src", 4.0, "s", 2.0)),
                TestAreaWriter.Area.box(51.30, -115.70, 51.31, -115.69,
                        Map.of("n", "Map only", "c", "", "src", 2.0, "s", 2.0)),
                TestAreaWriter.Area.box(-12.60, 132.40, -12.50, 132.50,
                        Map.of("n", "Kakadu National Park", "c", "", "src", 5.0, "s", 2.0)),
                TestAreaWriter.Area.box(-12.80, 132.40, -12.70, 132.50,
                        Map.of("n", "Indigenous Protected Area", "c", "", "src", 5.0, "s", 1.0))),
                true, List.of("CA", "AU"));
        ProtectedData d = new ProtectedData(new FileRangeSource(both), "protected/tiles/");
        ProtectedData.Check banff = d.check(51.15, -115.65, "CA");
        assertThat(banff.national()).contains("CPCAD").contains("Open Government Licence");
        assertThat(banff.complete()).isTrue();
        assertThat(banff.strictInside()).isNotNull();
        assertThat(d.check(51.305, -115.695, "CA").inside()).isEmpty();
        ProtectedData.Check kakadu = d.check(-12.55, 132.45, "AU");
        assertThat(kakadu.national()).contains("CAPAD");
        assertThat(kakadu.strictInside()).isNotNull();
        ProtectedData.Check ipa = d.check(-12.75, 132.45, "AU");
        assertThat(ipa.inside()).singleElement().satisfies(a -> assertThat(a.strict()).isFalse());
    }

    @Test
    @DisplayName("USA without PAD-US in the build: OpenStreetMap counts, and the check may be incomplete")
    void usWithoutPadUs(@TempDir Path osmOnly) throws Exception {
        TestAreaWriter.write(osmOnly, List.of(TestAreaWriter.Area.box(38.30, -120.30, 38.31, -120.29,
                Map.of("n", "Map only", "c", "", "src", 2.0, "s", 2.0))), true, List.of());
        ProtectedData.Check osm = new ProtectedData(new FileRangeSource(osmOnly), "protected/tiles/")
                .check(38.305, -120.295, "US");
        assertThat(osm.complete()).isFalse();
        assertThat(osm.national()).isNull();
        assertThat(osm.inside()).hasSize(1);
    }

    @Test
    @DisplayName("the sources file: the countries listed under \"national\"")
    void nationalList() {
        assertThat(ProtectedData.nationals("{\n \"eea\": true,\n \"national\": [\n  \"US\"\n ]\n}".getBytes()))
                .containsExactly("US");
        assertThat(ProtectedData.nationals("{\n \"national\": []\n}".getBytes())).isEmpty();
        assertThat(ProtectedData.nationals("{\"eea\": true}".getBytes())).isEmpty();
    }

    @Test
    @DisplayName("a new build in its own folder: protected/current.json points at it, and the backend switches over")
    void pointer(@TempDir Path root, @TempDir Path work) throws Exception {
        Path builds = root.resolve("protected/builds");
        Files.createDirectories(builds);
        TestAreaWriter.write(work.resolve("a"), List.of(TestAreaWriter.Area.box(46.70, 23.60, 46.80, 23.70,
                Map.of("n", "Dealurile Clujului", "c", "ROSCI0001", "src", 0.0, "s", 2.0))), true);
        Files.move(work.resolve("a/protected/tiles"), builds.resolve("A"));
        Files.writeString(root.resolve("protected/current.json"), "{\"dir\": \"protected/builds/A/\"}");
        ProtectedData d = new ProtectedData(new FileRangeSource(root), "protected/tiles/");
        ProtectedData.Check before = d.check(46.75, 23.65, "RO");
        assertThat(before.inside()).hasSize(1);
        assertThat(before.eeaSource()).isEqualTo(ProtectedData.SOURCE_EEA);

        // A newer build without that site, with its own source line.
        TestAreaWriter.write(work.resolve("b"), List.of(TestAreaWriter.Area.box(47.00, 23.00, 47.10, 23.10,
                Map.of("n", "Parcul Natural", "c", "RO123", "src", 1.0, "s", 1.0))), true);
        Files.move(work.resolve("b/protected/tiles"), builds.resolve("B"));
        Files.writeString(builds.resolve("B/areas.sources.json"), "{\"eea\": true, \"national\": [], \"labels\": "
                + "{\"EEA\": \"Natura 2000 (end 2025) and Nationally designated areas (2026-2027, version 25), "
                + "European Environment Agency (CC BY 4.0)\"}}");
        Files.writeString(root.resolve("protected/current.json"), "{\"dir\": \"protected/builds/B\"}");
        assertThat(d.check(46.75, 23.65, "RO").inside()).hasSize(1); // not looked yet: still A
        d.refreshNow();
        ProtectedData.Check after = d.check(46.75, 23.65, "RO");
        assertThat(after.inside()).isEmpty();
        assertThat(after.eeaSource()).contains("end 2025");
        assertThat(d.check(47.05, 23.05, "RO").inside()).hasSize(1);
    }

    @Test
    @DisplayName("the sources file: \"eea\": true only when it says so")
    void sourcesFile() {
        assertThat(ProtectedData.hasEea("{\n \"eea\": true,\n \"natura2000\": 27000\n}".getBytes())).isTrue();
        assertThat(ProtectedData.hasEea("{\n \"eea\": false,\n \"openstreetmap\": {}\n}".getBytes())).isFalse();
        assertThat(ProtectedData.hasEea("{}".getBytes())).isFalse();
    }

    @Test
    @DisplayName("a landscape protection is inside but not strict")
    void landscape() {
        ProtectedData.Check c = data.check(47.05, 23.05, "RO");
        assertThat(c.inside()).singleElement().satisfies(a -> assertThat(a.strict()).isFalse());
        assertThat(c.strictInside()).isNull();
    }

    @Test
    @DisplayName("a hole in an area is not inside it; its edge is near")
    void hole() {
        ProtectedData.Check c = data.check(46.25, 23.25, "RO");
        assertThat(c.inside()).isEmpty();
        assertThat(c.near()).singleElement().satisfies(a -> assertThat(a.name()).isEqualTo("Inel"));
        assertThat(data.check(46.22, 23.22, "RO").inside()).hasSize(1);
    }

    @Test
    @DisplayName("without the tiles the check says it is unavailable")
    void unavailable(@TempDir Path empty) {
        ProtectedData none = new ProtectedData(new FileRangeSource(empty), "protected/tiles/");
        assertThat(none.available()).isFalse();
        assertThatThrownBy(() -> none.check(46.75, 23.65, "RO"))
                .isInstanceOf(ProtectedData.ProtectedUnavailableException.class);
    }
}
