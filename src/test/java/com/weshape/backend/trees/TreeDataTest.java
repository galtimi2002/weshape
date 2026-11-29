package com.weshape.backend.trees;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Trees from OpenStreetMap")
class TreeDataTest {

    private final TreeData data = new TreeData(false, TreeData.DEFAULT_URL, 5);

    @Test
    @DisplayName("Overpass's answer reads: trees within 50 m, nearest first, heights in metres")
    void parse() throws Exception {
        String body = """
                {"elements":[
                  {"type":"node","id":2,"lat":46.77040,"lon":23.59000,"tags":{"natural":"tree","height":"12,5 m"}},
                  {"type":"node","id":1,"lat":46.77010,"lon":23.59000,"tags":{"natural":"tree"}},
                  {"type":"node","id":3,"lat":46.77200,"lon":23.59000,"tags":{"natural":"tree","height":"40ft"}},
                  {"type":"way","id":4}
                ]}""";
        TreesNear near = data.parse(body, 46.77, 23.59);
        assertThat(near.trees()).extracting(TreesNear.Tree::id).containsExactly("osm-n1", "osm-n2");
        assertThat(near.trees().get(0).heightM()).isNull();
        assertThat(near.trees().get(1).heightM()).isEqualTo(12.5);
        assertThat(near.trees().get(1).distanceM()).isBetween(44.0, 45.0);
        assertThat(near.attribution()).contains("OpenStreetMap");
    }

    @Test
    @DisplayName("height tags that are not metres are left out")
    void metres() {
        assertThat(TreeData.metres("8")).isEqualTo(8.0);
        assertThat(TreeData.metres("8.5 m")).isEqualTo(8.5);
        assertThat(TreeData.metres("30 ft")).isNull();
        assertThat(TreeData.metres("tall")).isNull();
        assertThat(TreeData.metres("0")).isNull();
    }

    @Test
    @DisplayName("switched off (tests, no network): no trees, never an error")
    void off() {
        assertThat(data.near(46.77, 23.59).trees()).isEmpty();
    }
}
