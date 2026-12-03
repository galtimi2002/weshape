package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("Roof planes from the roof drawn in the app")
class RoofPlanesTest {

    /** A 10 m (east–west) × 6 m (north–south) house round the middle. */
    static final List<double[]> HOUSE = List.of(new double[]{-5, -3}, new double[]{5, -3}, new double[]{5, 3}, new double[]{-5, 3});

    @Test
    @DisplayName("gable along the longer side: two halves facing north and south, plan ÷ cos(pitch), 0.5 m kept free at the edges")
    void gable() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "gable", 35, List.of());
        assertThat(r.footprintM2()).isCloseTo(60, within(1e-9));
        assertThat(r.ridgeDeg()).isCloseTo(90, within(1e-6)); // the ridge runs east–west
        assertThat(r.planes()).hasSize(2);
        double depth = 3 / Math.cos(Math.toRadians(35)); // eaves to ridge, on the slope
        double half = (10 - 1) * (depth - 1); // 0.5 m off each edge (the engineer, 2026-12-03)
        assertThat(30 / Math.cos(Math.toRadians(35)) * RoofPlanes.edgeShare(10, depth)).isCloseTo(half, within(1e-9));
        assertThat(r.planes()).allSatisfy(p -> assertThat(p.areaM2()).isCloseTo(half, within(1e-9)));
        assertThat(r.planes().stream().map(RoofPlanes::facing))
                .containsExactlyInAnyOrder(SolarPv.Facing.SOUTH, SolarPv.Facing.NORTH);
    }

    @Test
    @DisplayName("turned 90°: the halves face east and west")
    void turned() {
        List<double[]> ns = List.of(new double[]{-3, -5}, new double[]{3, -5}, new double[]{3, 5}, new double[]{-3, 5});
        RoofPlanes.Roof r = RoofPlanes.of(ns, "gable", 35, List.of());
        assertThat(r.planes().stream().map(RoofPlanes::facing)).containsOnly(SolarPv.Facing.EAST_OR_WEST);
    }

    @Test
    @DisplayName("hip: the ends take W²/4 of the plan each, the sides the rest")
    void hip() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "hip", 45, List.of());
        assertThat(r.planes()).hasSize(4);
        double slope = 1 / Math.cos(Math.toRadians(45));
        double edge = RoofPlanes.edgeShare(10, 3 * slope);
        assertThat(r.planes().get(0).areaM2()).isCloseTo((60 - 18) / 2 * slope * edge, within(1e-9));
        assertThat(r.planes().get(2).areaM2()).isCloseTo(9 * slope * edge, within(1e-9));
        assertThat(r.totalM2()).isCloseTo(60 * slope * edge, within(1e-9));
    }

    @Test
    @DisplayName("gambrel: panels on the two upper slopes (30°) only, over 60% of each half; what stands low on the steep part takes nothing")
    void gambrel() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "gambrel", 45, List.of());
        assertThat(r.pitchDeg()).isEqualTo(RoofPlanes.GAMBREL_UPPER_DEG);
        assertThat(r.planes()).hasSize(2);
        double slope = 1 / Math.cos(Math.toRadians(30));
        double upper = 3 * 0.6;
        double each = 30 * 0.6 * slope * RoofPlanes.edgeShare(10, upper * slope);
        assertThat(r.planes()).allSatisfy(p -> assertThat(p.areaM2()).isCloseTo(each, within(1e-9)));
        assertThat(r.planes().stream().map(RoofPlanes::facing))
                .containsExactlyInAnyOrder(SolarPv.Facing.SOUTH, SolarPv.Facing.NORTH);
        // A roof window low on the south side (2.5 m from the ridge, past the break at 1.8 m): nothing taken.
        RoofPlanes.Roof low = RoofPlanes.of(HOUSE, "gambrel", 45, List.of(new RoofPlanes.Thing("skylight", 0, -2.5)));
        assertThat(low.totalM2()).isCloseTo(r.totalM2(), within(1e-9));
        RoofPlanes.Roof high = RoofPlanes.of(HOUSE, "gambrel", 45, List.of(new RoofPlanes.Thing("skylight", 0, -1)));
        assertThat(r.totalM2() - high.totalM2()).isCloseTo(8.4, within(1e-9));
    }

    @Test
    @DisplayName("Dutch gable: hipped ends stopping halfway up (trapezoids), the sides take the rest")
    void dutchGable() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "dutchGable", 35, List.of());
        assertThat(r.planes()).hasSize(4);
        double slope = 1 / Math.cos(Math.toRadians(35));
        double edge = RoofPlanes.edgeShare(10, 3 * slope);
        double end = 1.5 * (6 - 1.5); // e × (W − e), e = half of the half-width
        assertThat(r.planes().get(2).areaM2()).isCloseTo(end * slope * edge, within(1e-9));
        assertThat(r.planes().get(0).areaM2()).isCloseTo((60 - 2 * end) / 2 * slope * edge, within(1e-9));
        assertThat(r.totalM2()).isCloseTo(60 * slope * edge, within(1e-9));
        // Larger sides than a hipped roof's.
        assertThat(r.planes().get(0).areaM2()).isGreaterThan(RoofPlanes.of(HOUSE, "hip", 35, List.of()).planes().get(0).areaM2());
    }

    @Test
    @DisplayName("flat: one plane, facing nowhere; 0.5 m off the edges, a chimney takes its 2 m²")
    void flat() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "flat", 35, List.of(new RoofPlanes.Thing("chimney", 1, 1)));
        assertThat(r.planes()).singleElement().satisfies(p -> {
            assertThat(p.flat()).isTrue();
            assertThat(p.areaM2()).isCloseTo(9 * 5 - 2, within(1e-9));
            assertThat(RoofPlanes.facing(p)).isEqualTo(SolarPv.Facing.FLAT);
        });
    }

    @Test
    @DisplayName("what stands on the roof is taken off the plane it stands on")
    void things() {
        RoofPlanes.Roof r = RoofPlanes.of(HOUSE, "gable", 35,
                List.of(new RoofPlanes.Thing("skylight", 0, -2), new RoofPlanes.Thing("chimney", 0, 2)));
        double half = 30 / Math.cos(Math.toRadians(35)) * RoofPlanes.edgeShare(10, 3 / Math.cos(Math.toRadians(35)));
        RoofPlanes.Plane south = r.planes().stream().filter(p -> RoofPlanes.facing(p) == SolarPv.Facing.SOUTH).findFirst().orElseThrow();
        RoofPlanes.Plane north = r.planes().stream().filter(p -> RoofPlanes.facing(p) == SolarPv.Facing.NORTH).findFirst().orElseThrow();
        assertThat(south.areaM2()).isCloseTo(half - 3 * 2.8, within(1e-9)); // a 1 × 0.8 m skylight with 1 m round it
        assertThat(north.areaM2()).isCloseTo(half - 2, within(1e-9));
    }

    @Test
    @DisplayName("an outline on the map, in metres round its middle")
    void metres() {
        List<double[]> m = RoofPlanes.metres(List.of(new double[]{23.0, 46.0}, new double[]{23.0001, 46.0}, new double[]{23.0001, 46.0001},
                new double[]{23.0, 46.0001}, new double[]{23.0, 46.0}));
        assertThat(m).hasSize(4);
        assertThat(Math.abs(RoofPlanes.area(m))).isCloseTo(111195 * 0.0001 * 111195 * 0.0001 * Math.cos(Math.toRadians(46.00005)), within(0.01));
    }
}
