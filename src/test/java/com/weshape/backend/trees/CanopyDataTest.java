package com.weshape.backend.trees;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Tree tops from the canopy height map")
class CanopyDataTest {

    @Test
    @DisplayName("the map square of a place: Strada Zorilor 37, Cluj, is in 1203202013")
    void quadkey() {
        assertThat(CanopyData.quadkey(46.7540, 23.5797, 10)).isEqualTo("1203202013");
        // Just north-east of 0,0 at zoom 2: east half (x = 2), upper middle row (y = 1).
        assertThat(CanopyData.quadkey(0.1, 0.1, 2)).isEqualTo("12");
    }

    @Test
    @DisplayName("each crown gives one tree top, its highest point; low plants and shoulders are left out")
    void tops() {
        int[][] grid = new int[20][20];
        // A crown 9 m high, falling off around its top at (5, 5).
        for (int r = 2; r <= 8; r++) {
            for (int c = 2; c <= 8; c++) {
                grid[r][c] = 9 - Math.max(Math.abs(r - 5), Math.abs(c - 5));
            }
        }
        // A second tree, 12 m, at (14, 14), with a flat top two pixels wide.
        grid[14][14] = 12;
        grid[14][15] = 12;
        grid[13][14] = 10;
        // A hedge, 2 m.
        grid[18][2] = 2;
        List<int[]> tops = CanopyData.tops(grid, 1.2);
        assertThat(tops).hasSize(2);
        assertThat(tops.get(0)).containsExactly(14, 14, 12);
        assertThat(tops.get(1)).containsExactly(5, 5, 9);
    }

    @Test
    @DisplayName("switched off (tests, no network): no tree tops, never an error")
    void off() {
        assertThat(new CanopyData(false, (com.weshape.backend.wind.RangeSource) null).crowns(46.754, 23.5797, 50)).isEmpty();
    }
}
