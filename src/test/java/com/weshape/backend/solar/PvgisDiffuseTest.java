package com.weshape.backend.solar;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

@DisplayName("PVGIS MRcalc: the diffuse share of the light each month")
class PvgisDiffuseTest {

    static final PvgisClient CLIENT = new PvgisClient("http://unused/api/v5_3/PVcalc", Duration.ofSeconds(1));

    /** Two years; January's two values weighed by each year's light. */
    static String answer(boolean allMonths) {
        StringBuilder b = new StringBuilder("{\"outputs\":{\"monthly\":[");
        b.append("{\"year\":2020,\"month\":1,\"H(h)_m\":30,\"Kd\":0.6},{\"year\":2021,\"month\":1,\"H(h)_m\":10,\"Kd\":0.8}");
        if (allMonths) {
            for (int m = 2; m <= 12; m++) b.append(",{\"year\":2020,\"month\":").append(m).append(",\"H(h)_m\":100,\"Kd\":0.4}");
        }
        return b.append("]}}").toString();
    }

    @Test
    @DisplayName("each month the mean of the years, weighed by their light")
    void parse() throws IOException {
        double[] d = CLIENT.parseDiffuse(answer(true));
        assertThat(d[0]).isCloseTo((30 * 0.6 + 10 * 0.8) / 40, within(1e-12));
        assertThat(d[11]).isCloseTo(0.4, within(1e-12));
    }

    @Test
    @DisplayName("a month missing: not taken")
    void missing() {
        assertThatThrownBy(() -> CLIENT.parseDiffuse(answer(false))).isInstanceOf(IOException.class);
    }
}
