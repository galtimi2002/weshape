package com.weshape.backend.solar;

import com.weshape.backend.calc.Shading;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Our shade against PVGIS's own (Gál Timea, 2026-11-30): the same buildings and trees given to PVGIS as a
 * horizon of its own ("userhorizon"), and the PV output compared with an open horizon. Asks PVGIS over
 * the internet, so it runs only when asked: {@code PVGIS_LIVE=1 mvn test -Dtest=ShadeAgainstPvgisLiveTest}.
 * Prints both numbers.
 */
@EnabledIfEnvironmentVariable(named = "PVGIS_LIVE", matches = "1")
@DisplayName("Shade: ours against PVGIS with the same horizon (live, on request)")
class ShadeAgainstPvgisLiveTest {

    @Test
    @DisplayName("Cluj, a south roof at 35°, a 20 m block 15 m south and a taller one behind: within 3 percentage points")
    void cluj() throws Exception {
        double lat = 46.77, lon = 23.59;
        PvgisClient pvgis = new PvgisClient(PvgisClient.DEFAULT_URL, Duration.ofSeconds(30));
        Shading.Spot middle = new Shading.Spot(0, -1.5, 7, 0, -Math.sin(Math.toRadians(35)), Math.cos(Math.toRadians(35)));
        List<Shading.Obstacle> around = List.of(
                Shading.Obstacle.block("block", List.of(new double[] {-10, -25}, new double[] {10, -25},
                        new double[] {10, -18}, new double[] {-10, -18}), 20),
                // Buildings only: PVGIS's horizon cannot let light through, as a tree crown does (15%).
                Shading.Obstacle.block("tall", List.of(new double[] {15, -40}, new double[] {30, -40},
                        new double[] {30, -30}, new double[] {15, -30}), 30));
        double[] horizon = Shading.horizon(middle, around, 36);

        SolarPoint open = pvgis.fetchWithHorizon(lat, lon, 35, 0, new double[36]);
        SolarPoint shaded = pvgis.fetchWithHorizon(lat, lon, 35, 0, horizon);
        double theirs = 1 - shaded.pvout() / open.pvout();

        double[] diffuse = pvgis.fetchDiffuseShare(lat, lon);
        double ours = Shading.of(List.of(middle), around, lat, diffuse, open.pvoutMonthly()).yearLoss();

        System.out.printf("Shade lost: ours %.1f%%, PVGIS with the same horizon %.1f%%%n", ours * 100, theirs * 100);
        assertThat(ours).isCloseTo(theirs, within(0.03));
    }
}
