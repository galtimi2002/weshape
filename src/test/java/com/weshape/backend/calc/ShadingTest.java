package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("Shade from the buildings and trees around, hour by hour over a year")
class ShadingTest {

    static final double CLUJ = 46.77;
    /** A 10 × 6 m house, its ridge east–west, 6 m to the eaves; the spots on its south half. */
    static final List<double[]> HOUSE = List.of(new double[] {-5, -3}, new double[] {5, -3}, new double[] {5, 3}, new double[] {-5, 3});

    static List<Shading.Spot> southHalf() {
        RoofPlanes.Roof roof = RoofPlanes.of(HOUSE, "gable", 35, List.of());
        return RoofPlanes.spots(HOUSE, roof, Set.of(1), 6, CLUJ, 40);
    }

    static Shading.Obstacle block(double y0, double y1, double height) {
        return Shading.Obstacle.block("block", List.of(new double[] {-10, y0}, new double[] {10, y0}, new double[] {10, y1},
                new double[] {-10, y1}), height);
    }

    @Test
    @DisplayName("the sun at noon in Cluj: about 67° high at midsummer, 20° at midwinter, due south")
    void sun() {
        double[] summer = SunPath.position(CLUJ, 172, 12), winter = SunPath.position(CLUJ, 355, 12);
        assertThat(summer[0]).isCloseTo(90 - CLUJ + 23.45, within(0.5));
        assertThat(winter[0]).isCloseTo(90 - CLUJ - 23.45, within(0.5));
        assertThat(summer[1]).isCloseTo(180, within(1e-6));
        assertThat(SunPath.position(CLUJ, 80, 8)[1]).isBetween(90.0, 135.0); // the morning sun in the south-east
        assertThat(SunPath.month(1)).isZero();
        assertThat(SunPath.month(365)).isEqualTo(11);
    }

    @Test
    @DisplayName("the spots: on the south half of the roof, facing south at 35°, above the eaves")
    void spots() {
        List<Shading.Spot> spots = southHalf();
        assertThat(spots).isNotEmpty().allSatisfy(s -> {
            assertThat(s.y()).isNegative();
            assertThat(s.z()).isGreaterThan(6);
            assertThat(s.ny()).isCloseTo(-Math.sin(Math.toRadians(35)), within(1e-9));
        });
    }

    @Test
    @DisplayName("nothing around: no shade")
    void nothing() {
        Shading.Result r = Shading.of(southHalf(), List.of(), CLUJ, null, null);
        assertThat(r.yearLoss()).isZero();
        assertThat(r.main()).isNull();
    }

    @Test
    @DisplayName("a 20 m block 15 m to the south shades the panels in winter, not in summer")
    void southBlock() {
        Shading.Obstacle south = block(-25, -18, 20);
        Shading.Result r = Shading.of(southHalf(), List.of(south), CLUJ, null, null);
        assertThat(r.directShaded()[11]).isGreaterThan(0.5); // December
        assertThat(r.directShaded()[5]).isZero(); // June
        assertThat(r.hoursPerDay()[0]).isGreaterThan(2);
        assertThat(r.yearLoss()).isBetween(0.08, 0.30);
        assertThat(r.main()).isSameAs(south);
        assertThat(r.mainShare()).isCloseTo(1, within(1e-9));
    }

    @Test
    @DisplayName("the same block to the north: no shade on a south roof")
    void northBlock() {
        assertThat(Shading.of(southHalf(), List.of(block(18, 25, 20)), CLUJ, null, null).yearLoss()).isZero();
    }

    @Test
    @DisplayName("a tree close to the south shades too; a low one far off does not")
    void trees() {
        assertThat(Shading.of(southHalf(), List.of(Shading.Obstacle.tree("t", 0, -8, 12)), CLUJ, null, null).yearLoss())
                .isGreaterThan(0.02);
        assertThat(Shading.of(southHalf(), List.of(Shading.Obstacle.tree("t", 0, -40, 4)), CLUJ, null, null).yearLoss())
                .isZero();
    }

    @Test
    @DisplayName("a tree crown holds back 85% of the direct light (the engineer), two crowns 1 − 0.15², a building all")
    void treeLetsSomeThrough() {
        Shading.Spot s = new Shading.Spot(0, 0, 1, 0, 0, 1);
        double sx = 0, sy = -Math.cos(Math.toRadians(20)), sz = Math.sin(Math.toRadians(20)); // low sun in the south
        Shading.Obstacle near = Shading.Obstacle.tree("near", 0, -6, 12), far = Shading.Obstacle.tree("far", 0, -14, 16);
        assertThat(Shading.blocked(s, sx, sy, sz, List.of(near))[0]).isCloseTo(0.85, within(1e-9));
        assertThat(Shading.blocked(s, sx, sy, sz, List.of(near, far))[0]).isCloseTo(1 - 0.15 * 0.15, within(1e-9));
        assertThat(Shading.blocked(s, sx, sy, sz, List.of(near, block(-30, -20, 30)))[0]).isEqualTo(1.0);
        assertThat(Shading.blocked(s, sx, sy, sz, List.of())[1]).isEqualTo(-1.0);
        assertThat(Shading.crownM(12)).isCloseTo(3.6, within(1e-9)); // 0.3 × height, no 4 m cap
        assertThat(Shading.crownM(22)).isCloseTo(6.6, within(1e-9));
        assertThat(Shading.crownM(3)).isEqualTo(1.5);
    }

    @Test
    @DisplayName("over 40% of the panels' direct light shaded: the report warns")
    void warn() {
        Shading.Result r = Shading.of(southHalf(), List.of(block(-12, -6, 30)), CLUJ, null, null);
        assertThat(r.yearShaded()).isGreaterThan(0.40);
        assertThat(r.warn()).isTrue();
        assertThat(Shading.of(southHalf(), List.of(), CLUJ, null, null).warn()).isFalse();
    }

    @Test
    @DisplayName("shade takes only the direct light: more diffuse light, less lost")
    void diffuse() {
        Shading.Obstacle south = block(-25, -18, 20);
        double[] cloudy = new double[12], clear = new double[12];
        Arrays.fill(cloudy, 0.8);
        Arrays.fill(clear, 0.2);
        double lostCloudy = Shading.of(southHalf(), List.of(south), CLUJ, cloudy, null).yearLoss();
        double lostClear = Shading.of(southHalf(), List.of(south), CLUJ, clear, null).yearLoss();
        assertThat(lostCloudy).isLessThan(lostClear * 0.6);
    }

    @Test
    @DisplayName("a wall facing north gets no direct sun at midday in winter: nothing to lose")
    void wallAway() {
        Shading.Spot north = new Shading.Spot(0, 4, 3, 0, 1, 0);
        Shading.Result r = Shading.of(List.of(north), List.of(block(18, 25, 20)), CLUJ, null, null);
        assertThat(r.directShaded()[11]).isZero();
    }

    @Test
    @DisplayName("the horizon from the roof: the block to the south stands about 37–42° high, nothing to the north")
    void horizon() {
        Shading.Spot middle = new Shading.Spot(0, -1.5, 7, 0, -0.57, 0.82);
        double[] h = Shading.horizon(middle, List.of(block(-25, -18, 20)), 36);
        assertThat(h[18]).isCloseTo(Math.toDegrees(Math.atan2(13, 16.5)), within(0.5)); // due south
        assertThat(h[0]).isZero(); // north
        assertThat(h[9]).isZero(); // east: the block is 20 m wide, it does not reach there
    }

    @Test
    @DisplayName("checked another way: sun under that horizon = in shade; the two agree month by month")
    void horizonAgrees() {
        Shading.Spot middle = new Shading.Spot(0, -1.5, 7, 0, -Math.sin(Math.toRadians(35)), Math.cos(Math.toRadians(35)));
        // Buildings only: a horizon cannot let light through, a tree crown does (15%).
        List<Shading.Obstacle> around = List.of(block(-25, -18, 20), block(-60, -45, 30));
        double[] h = Shading.horizon(middle, around, 360);
        Shading.Result r = Shading.of(List.of(middle), around, CLUJ, null, null);
        double[] shaded = new double[12], total = new double[12];
        for (int day = 1; day <= 365; day++) {
            int m = SunPath.month(day);
            for (int hour = 0; hour < 24; hour++) {
                double[] sun = SunPath.position(CLUJ, day, hour + 0.5);
                if (sun[0] <= 0) continue;
                double el = Math.toRadians(sun[0]), az = Math.toRadians(sun[1]);
                double cos = middle.nx() * Math.cos(el) * Math.sin(az) + middle.ny() * Math.cos(el) * Math.cos(az)
                        + middle.nz() * Math.sin(el);
                if (cos <= 0) continue;
                double w = SunPath.clearBeam(sun[0]) * cos;
                total[m] += w;
                if (sun[0] < h[(int) Math.round(sun[1]) % 360]) shaded[m] += w;
            }
        }
        for (int m = 0; m < 12; m++) {
            double other = total[m] > 0 ? shaded[m] / total[m] : 0;
            assertThat(r.directShaded()[m]).as("month " + (m + 1)).isCloseTo(other, within(0.03));
        }
    }
}
