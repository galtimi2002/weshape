package com.weshape.backend.climate;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/**
 * The average 2 m air temperature of each calendar month on a regular grid, as written by
 * tool/climate_build.py (ERA5, 2016-2025, 0.25°). Layout, all big-endian, gzipped:
 * {@code "WSCLIM1\0"}, rows and columns (int32), latitude of row 0, longitude of column 0 and the step
 * (float32), then 12 × rows × columns int16 tenths of a degree Celsius, January first, row by row;
 * -32768 = no data.
 */
public final class ClimateGrid {

    static final byte[] MAGIC = {'W', 'S', 'C', 'L', 'I', 'M', '1', 0};
    static final short NO_DATA = Short.MIN_VALUE;

    private final int rows;
    private final int columns;
    private final double lat0;
    private final double lon0;
    private final double step;
    private final short[] tenths;

    ClimateGrid(int rows, int columns, double lat0, double lon0, double step, short[] tenths) {
        if (tenths.length != 12L * rows * columns) throw new IllegalArgumentException("Wrong number of values");
        this.rows = rows;
        this.columns = columns;
        this.lat0 = lat0;
        this.lon0 = lon0;
        this.step = step;
        this.tenths = tenths;
    }

    /** Reads the gzipped file. */
    public static ClimateGrid read(byte[] gzipped) throws IOException {
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(gzipped), 1 << 16);
             DataInputStream data = new DataInputStream(in)) {
            byte[] magic = new byte[8];
            data.readFully(magic);
            if (!Arrays.equals(magic, MAGIC)) throw new IOException("Not a climate grid");
            int rows = data.readInt();
            int columns = data.readInt();
            double lat0 = data.readFloat();
            double lon0 = data.readFloat();
            double step = data.readFloat();
            if (rows <= 0 || columns <= 0 || rows > 10_000 || columns > 10_000 || !(step > 0)) {
                throw new IOException("Unexpected grid size " + rows + " x " + columns + ", step " + step);
            }
            byte[] raw = new byte[12 * rows * columns * 2];
            data.readFully(raw);
            short[] tenths = new short[12 * rows * columns];
            ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN).asShortBuffer().get(tenths);
            return new ClimateGrid(rows, columns, lat0, lon0, step, tenths);
        }
    }

    /**
     * The average temperature of each month (°C, January first) at the nearest grid point, or null
     * when the grid has no value there.
     */
    public double[] monthlyMeanC(double lat, double lon) {
        if (!(lat >= -90 && lat <= 90) || !Double.isFinite(lon)) throw new IllegalArgumentException("Not a place on the globe");
        int row = (int) Math.round((lat0 - lat) / step);
        row = Math.max(0, Math.min(rows - 1, row));
        int column = Math.floorMod((int) Math.round((lon - lon0) / step), columns);
        double[] out = new double[12];
        for (int m = 0; m < 12; m++) {
            short v = tenths[(m * rows + row) * columns + column];
            if (v == NO_DATA) return null;
            out[m] = v / 10.0;
        }
        return out;
    }
}
