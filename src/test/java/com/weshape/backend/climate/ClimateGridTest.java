package com.weshape.backend.climate;

import com.weshape.backend.wind.RangeSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The layout written by tool/climate_build.py, on a small 10° grid. */
@DisplayName("The monthly temperature grid")
class ClimateGridTest {

    /** 19 rows (90 to −90), 36 columns (0 to 350): value = month × 100 + row (tenths of a degree). */
    static byte[] sample(boolean holeAtCluj) throws IOException {
        int rows = 19, columns = 36;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.write(ClimateGrid.MAGIC);
            out.writeInt(rows);
            out.writeInt(columns);
            out.writeFloat(90);
            out.writeFloat(0);
            out.writeFloat(10);
            for (int m = 0; m < 12; m++) {
                for (int r = 0; r < rows; r++) {
                    for (int c = 0; c < columns; c++) {
                        boolean hole = holeAtCluj && r == 4 && c == 2;
                        out.writeShort(hole ? ClimateGrid.NO_DATA : m * 100 + r);
                    }
                }
            }
        }
        return bytes.toByteArray();
    }

    @Test
    @DisplayName("the nearest point, rows from the north, longitudes west of Greenwich wrapping round")
    void lookup() throws IOException {
        ClimateGrid grid = ClimateGrid.read(sample(false));
        double[] cluj = grid.monthlyMeanC(46.77, 23.59); // row 4 (50°N), column 2 (20°E)
        assertThat(cluj[0]).isEqualTo(0.4);
        assertThat(cluj[6]).isEqualTo(60.4);
        double[] west = grid.monthlyMeanC(-33.9, -70.6); // row 12 (−30°), column 29 (290° = −70°)
        assertThat(west[0]).isEqualTo(1.2);
        assertThat(grid.monthlyMeanC(90, 0)[11]).isEqualTo(110.0);
        assertThat(grid.monthlyMeanC(-90, 359)[0]).isEqualTo(1.8);
    }

    @Test
    @DisplayName("no value there: null; not a place, or not a climate grid: refused")
    void faults() throws IOException {
        assertThat(ClimateGrid.read(sample(true)).monthlyMeanC(46.77, 23.59)).isNull();
        ClimateGrid grid = ClimateGrid.read(sample(false));
        assertThatThrownBy(() -> grid.monthlyMeanC(91, 0)).isInstanceOf(IllegalArgumentException.class);
        byte[] wrong = sample(false);
        assertThatThrownBy(() -> ClimateGrid.read(java.util.Arrays.copyOf(wrong, 20))).isInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("read from storage once; without the file, no climate (and no crash)")
    void fromStorage() throws IOException {
        byte[] file = sample(false);
        int[] reads = {0};
        RangeSource source = new RangeSource() {
            @Override
            public byte[] read(String key, long offset, int length) {
                throw new UnsupportedOperationException();
            }

            @Override
            public byte[] readAll(String key) throws IOException {
                if (!key.equals("climate/t2m-monthly.bin.gz")) throw new FileNotFoundException(key);
                reads[0]++;
                return file;
            }

            @Override
            public String describe() {
                return "test";
            }
        };
        ClimateData data = new ClimateData(source, "climate/");
        assertThat(data.monthlyMeanC(46.77, 23.59)[0]).isEqualTo(0.4);
        assertThat(data.monthlyMeanC(0, 0)).isNotNull();
        assertThat(reads[0]).isEqualTo(1);

        ClimateData missing = new ClimateData(source, "elsewhere/");
        assertThat(missing.monthlyMeanC(46.77, 23.59)).isNull();
        assertThat(new ClimateData(null, "climate/").monthlyMeanC(0, 0)).isNull();
    }

    @Test
    @DisplayName("a rebuilt table is read again when its description says so, and the report names its years")
    void rebuilt() throws IOException {
        java.util.Map<String, byte[]> files = new java.util.HashMap<>();
        files.put("climate/t2m-monthly.bin.gz", sample(false));
        files.put("climate/t2m-monthly.json",
                "{\"years\": [2016, 2025], \"built\": \"2026-11-22T10:00Z\"}".getBytes());
        int[] reads = {0};
        RangeSource source = new RangeSource() {
            @Override
            public byte[] read(String key, long offset, int length) {
                throw new UnsupportedOperationException();
            }

            @Override
            public byte[] readAll(String key) throws IOException {
                byte[] b = files.get(key);
                if (b == null) throw new FileNotFoundException(key);
                if (key.endsWith(".gz")) reads[0]++;
                return b;
            }

            @Override
            public String describe() {
                return "test";
            }
        };
        ClimateData data = new ClimateData(source, "climate/");
        assertThat(data.monthlyMeanC(46.77, 23.59)[0]).isEqualTo(0.4);
        assertThat(ClimateData.source()).contains("2016–2025");
        data.refreshNow();
        data.monthlyMeanC(46.77, 23.59);
        assertThat(reads[0]).isEqualTo(1); // same "built": not read again

        files.put("climate/t2m-monthly.bin.gz", sample(true));
        files.put("climate/t2m-monthly.json",
                "{\"years\": [2017, 2026], \"built\": \"2027-03-10T06:00Z\"}".getBytes());
        assertThat(data.monthlyMeanC(46.77, 23.59)).isNotNull(); // not looked yet
        data.refreshNow();
        assertThat(data.monthlyMeanC(46.77, 23.59)).isNull(); // the new table has a hole there
        assertThat(reads[0]).isEqualTo(2);
        assertThat(ClimateData.source()).contains("2017–2026");
    }
}
