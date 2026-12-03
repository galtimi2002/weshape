package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Where a small wind turbine could stand on a drawn plot (Gál Timea, 2026-12-03). */
@DisplayName("Turbine spot on the plot")
public class TurbineSpotTest {

    static final double LAT = 46.77, LON = 23.6;

    /** A rectangle w m east-west and h m north-south, its south-west corner x, y m from (LAT, LON); [lat, lon]. */
    public static List<double[]> rect(double x, double y, double w, double h) {
        double k = RoofPlanes.M_PER_DEG * Math.cos(Math.toRadians(LAT));
        double s = LAT + y / RoofPlanes.M_PER_DEG, n = LAT + (y + h) / RoofPlanes.M_PER_DEG;
        double west = LON + x / k, east = LON + (x + w) / k;
        return List.of(new double[]{s, west}, new double[]{s, east}, new double[]{n, east}, new double[]{n, west});
    }

    @Test
    @DisplayName("a square plot of 100 × 100 m: the middle is 50 m from every side")
    void square() {
        assertThat(TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), null, null)).isCloseTo(50, within(0.5));
    }

    @Test
    @DisplayName("a long, narrow plot of 4,000 m² (20 × 200 m): only 10 m, far short of the 30 m a 5 kW turbine needs")
    void narrow() {
        double d = TurbineSpot.farthestFromSides(rect(0, 0, 20, 200), null, null);
        assertThat(d).isCloseTo(10, within(0.5));
        assertThat(d).isLessThan(Wind.setbackM(20));
    }

    @Test
    @DisplayName("the 5 kW turbine on its 20 m tower: × 1.5 = 30 m from every side (the expert's rule)")
    void setback() {
        assertThat(Wind.setbackM(20)).isCloseTo(30, within(1e-9));
        assertThat(Wind.setbackM(30)).isCloseTo(45, within(1e-9));
    }

    @Test
    @DisplayName("the house in the middle of an 80 × 80 m plot: the turbine stands beside it, still about 35 m in")
    void houseInTheMiddle() {
        double d = TurbineSpot.farthestFromSides(rect(0, 0, 80, 80), null, rect(35, 35, 10, 10));
        assertThat(d).isBetween(34.5, 35.5);
    }

    @Test
    @DisplayName("only a 10 m strip along one side is free: no spot is more than 10 m in")
    void freeStrip() {
        double d = TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), List.of(rect(0, 0, 100, 10)), null);
        assertThat(d).isLessThanOrEqualTo(10.5);
    }

    @Test
    @DisplayName("a free part in the middle of a large plot: far enough")
    void freeMiddle() {
        double d = TurbineSpot.farthestFromSides(rect(0, 0, 120, 120), List.of(rect(40, 40, 40, 40)), null);
        assertThat(d).isCloseTo(60, within(0.5));
    }

    @Test
    @DisplayName("a further check (the trees and buildings around): only the spots that pass it count")
    void check() {
        double k = RoofPlanes.M_PER_DEG * Math.cos(Math.toRadians(LAT));
        // Only spots within 20 m of the west side pass: the best of them is 20 m in.
        TurbineSpot.Check west = (lat, lon) -> (lon - LON) * k <= 20;
        assertThat(TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), null, null, west)).isCloseTo(20, within(0.5));
        assertThat(TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), null, null, (lat, lon) -> false)).isZero();
        assertThat(TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), null, null, null)).isCloseTo(50, within(0.5));
    }

    @Test
    @DisplayName("no plot, or a 'part' free with nothing drawn: no spot")
    void nothing() {
        assertThat(TurbineSpot.farthestFromSides(null, null, null)).isZero();
        assertThat(TurbineSpot.farthestFromSides(rect(0, 0, 100, 100), List.of(), null)).isZero();
    }

    @Test
    @DisplayName("an L-shaped plot: the best spot is in the corner where the two arms meet, about 17.6 m in")
    void lShape() {
        // 100 × 30 m along the bottom and 30 × 100 m up the left side. In the arms only 15 m; in the corner
        // square a spot (a, a) is a from the outer sides and √2 (30 − a) from the inner corner, so the best is
        // a = 30√2 / (1 + √2) ≈ 17.57 m.
        double k = RoofPlanes.M_PER_DEG * Math.cos(Math.toRadians(LAT));
        double[][] m = {{0, 0}, {100, 0}, {100, 30}, {30, 30}, {30, 100}, {0, 100}};
        List<double[]> ring = new java.util.ArrayList<>();
        for (double[] p : m) ring.add(new double[]{LAT + p[1] / RoofPlanes.M_PER_DEG, LON + p[0] / k});
        assertThat(TurbineSpot.farthestFromSides(ring, null, null))
                .isCloseTo(30 * Math.sqrt(2) / (1 + Math.sqrt(2)), within(0.3));
    }
}
