package com.weshape.backend.building;

import static com.weshape.backend.building.TestWkb.LAT;
import static com.weshape.backend.building.TestWkb.LON;
import static com.weshape.backend.building.TestWkb.polygon;
import static com.weshape.backend.building.TestWkb.rect;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.weshape.backend.wind.RangeSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Building lookup")
class BuildingDataTest {

    static final String INDEX = """
            {"release":"2026-10-21.0","built":"2026-11-10T00:00:00Z",
             "base":"https://example.org/release/2026-10-21.0/theme=buildings/type=building/",
             "files":[["part-1.parquet",20,40,30,50],["part-2.parquet",-10,-10,0,0]]}""";

    /** The house at the place, a neighbour 6 m east, a shed 30 m north, a block 200 m away. */
    static List<BuildingReader.Raw> street() {
        return List.of(
                new BuildingReader.Raw("block", polygon(rect(200, 0, 230, 30)), 18.0, 6, "flat", null, "apartments"),
                new BuildingReader.Raw("shed", polygon(rect(0, 30, 4, 34)), null, null, null, null, null),
                new BuildingReader.Raw("house", polygon(rect(-5, -5, 5, 15)), 7.5, 2, "gabled", 90.0, "house"),
                new BuildingReader.Raw("neighbour", polygon(rect(11, -5, 21, 5)), null, 1, null, null, "house"));
    }

    static class FakeReader implements BuildingReader {
        final List<List<String>> calls = new ArrayList<>();
        List<Raw> rows = street();

        @Override
        public List<Raw> read(List<String> files, double w, double s, double e, double n) {
            calls.add(files);
            assertThat(w).isLessThan(LON);
            assertThat(e).isGreaterThan(LON);
            assertThat(s).isLessThan(LAT);
            assertThat(n).isGreaterThan(LAT);
            return rows;
        }
    }

    static RangeSource source(String index) {
        return new RangeSource() {
            @Override
            public byte[] read(String key, long offset, int length) throws IOException {
                throw new UnsupportedOperationException();
            }

            @Override
            public byte[] readAll(String key) throws IOException {
                if (index == null || !key.equals("buildings/index.json")) {
                    throw new FileNotFoundException(key);
                }
                return index.getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public String describe() {
                return "test";
            }
        };
    }

    @Test
    @DisplayName("the building at the place, with walls; neighbours within 50 m, nearest first")
    void inside() {
        FakeReader reader = new FakeReader();
        BuildingData data = new BuildingData(source(INDEX), "buildings/index.json", reader);
        BuildingsAt at = data.at(LAT, LON);
        assertThat(reader.calls).containsExactly(
                List.of("https://example.org/release/2026-10-21.0/theme=buildings/type=building/part-1.parquet"));
        assertThat(at.release()).isEqualTo("2026-10-21.0");
        assertThat(at.attribution()).contains("OpenStreetMap");
        BuildingsAt.Building house = at.building();
        assertThat(house.id()).isEqualTo("house");
        assertThat(house.areaM2()).isCloseTo(200, within(0.5));
        assertThat(house.distanceM()).isZero();
        assertThat(house.heightM()).isEqualTo(7.5);
        assertThat(house.floors()).isEqualTo(2);
        assertThat(house.roofShape()).isEqualTo("gabled");
        assertThat(house.kind()).isEqualTo("house");
        assertThat(house.walls()).hasSize(4);
        assertThat(house.mainAxisDeg()).isEqualTo(0.0);
        assertThat(house.outline()).hasSize(5);
        assertThat(at.nearby()).extracting(BuildingsAt.Building::id).containsExactly("neighbour", "shed");
        BuildingsAt.Building neighbour = at.nearby().get(0);
        assertThat(neighbour.distanceM()).isCloseTo(6, within(0.1));
        assertThat(neighbour.bearingDeg()).isBetween(100.0, 130.0);
        assertThat(neighbour.walls()).isNull();

        // Asked again: from memory.
        data.at(LAT, LON);
        assertThat(reader.calls).hasSize(1);
    }

    @Test
    @DisplayName("just outside a building: the nearest within 20 m; nothing near: no building")
    void outside() {
        BuildingsAt near = BuildingData.answer(street(), TestWkb.lat(-12), TestWkb.lon(0), "r");
        assertThat(near.building().id()).isEqualTo("house");
        assertThat(near.building().distanceM()).isCloseTo(7, within(0.1));

        BuildingsAt none = BuildingData.answer(street(), TestWkb.lat(-60), TestWkb.lon(100), "r");
        assertThat(none.building()).isNull();
        assertThat(none.nearby()).isEmpty();
    }

    @Test
    @DisplayName("a broken outline is skipped, not an error")
    void broken() {
        List<BuildingReader.Raw> rows = new ArrayList<>(street());
        rows.add(new BuildingReader.Raw("broken", new byte[] {1, 2, 3}, null, null, null, null, null));
        assertThat(BuildingData.answer(rows, LAT, LON, "r").building().id()).isEqualTo("house");
    }

    @Test
    @DisplayName("without an index, or when the files cannot be read: unavailable")
    void unavailable() {
        assertThat(new BuildingData(null, "buildings/index.json", new FakeReader()).available()).isFalse();
        BuildingData noIndex = new BuildingData(source(null), "buildings/index.json", new FakeReader());
        assertThat(noIndex.available()).isFalse();
        assertThatThrownBy(() -> noIndex.at(LAT, LON)).isInstanceOf(BuildingData.BuildingsUnavailableException.class);

        BuildingReader failing = (files, w, s, e, n) -> {
            throw new IOException("network");
        };
        BuildingData broken = new BuildingData(source(INDEX), "buildings/index.json", failing);
        assertThat(broken.available()).isTrue();
        assertThatThrownBy(() -> broken.at(LAT, LON)).isInstanceOf(BuildingData.BuildingsUnavailableException.class);
    }

    @Test
    @DisplayName("the index lists only the files that touch the square")
    void index() throws IOException {
        BuildingIndex idx = BuildingIndex.parse(INDEX.getBytes(StandardCharsets.UTF_8));
        assertThat(idx.files()).hasSize(2);
        assertThat(idx.filesFor(-5, -5, -4, -4)).containsExactly(idx.base() + "part-2.parquet");
        assertThat(idx.filesFor(100, 10, 101, 11)).isEmpty();
        assertThatThrownBy(() -> BuildingIndex.parse("{\"release\":\"x\"}".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("farther buildings count where their shadow reaches, on the side the sun comes from")
    void shadeReach() {
        List<BuildingReader.Raw> near = List.of(
                new BuildingReader.Raw("house", polygon(rect(-5, -5, 5, 5)), 7.0, 2, null, null, "house"),
                // 80 m south, 7 m: its shadow (26 m) does not reach.
                new BuildingReader.Raw("low-south", polygon(rect(-5, -90, 5, -80)), 7.0, null, null, null, null));
        List<BuildingReader.Raw> tall = List.of(
                // 150 m south, 60 m: shadow 224 m, reaches.
                new BuildingReader.Raw("tower-south", polygon(rect(-10, -170, 10, -150)), 60.0, null, null, null, null),
                // 150 m north, 60 m: tall enough, but the sun never comes from there.
                new BuildingReader.Raw("tower-north", polygon(rect(-10, 150, 10, 170)), 60.0, null, null, null, null),
                // 400 m south-west, 25 floors (100 m): shadow 373 m, does not reach.
                new BuildingReader.Raw("floors-far", polygon(rect(-300, -300, -280, -280)), null, 25, null, null, null),
                // The house again (a tall read can repeat a near building).
                new BuildingReader.Raw("house", polygon(rect(-5, -5, 5, 5)), 7.0, 2, null, null, "house"));
        BuildingsAt at = BuildingData.answer(near, tall, LAT, LON, "r");
        assertThat(at.building().id()).isEqualTo("house");
        assertThat(at.nearby()).extracting(BuildingsAt.Building::id).containsExactly("tower-south");
    }

    @Test
    @DisplayName("a building's height for its shadow, and which side the sun comes from")
    void heightAndSide() {
        assertThat(BuildingData.heightOf(new BuildingReader.Raw("a", null, 21.0, 3, null, null, null), 100)).isEqualTo(21.0);
        assertThat(BuildingData.heightOf(new BuildingReader.Raw("a", null, null, 3, null, null, null), 100)).isEqualTo(9.0); // 3 m a floor (the engineer)
        assertThat(BuildingData.heightOf(new BuildingReader.Raw("a", null, null, null, null, null, null), 20)).isEqualTo(3.0);
        assertThat(BuildingData.sunnySide(180, 46.8)).isTrue();
        assertThat(BuildingData.sunnySide(0, 46.8)).isFalse();
        assertThat(BuildingData.sunnySide(0, -33.9)).isTrue();
        assertThat(BuildingData.sunnySide(0, 5)).isTrue();
        assertThat(BuildingData.FAR_MIN_HEIGHT_M).isEqualTo(13.0);
    }
}
