package com.weshape.backend.protect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.weshape.backend.wind.FileRangeSource;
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
