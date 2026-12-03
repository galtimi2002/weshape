package com.weshape.backend.protect;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPOutputStream;

/**
 * Writes small protected-area tile sets the way the build workflow does (gzip MVT polygons + WSTI index), for tests.
 * Each area goes whole into every z10 tile its bounding box touches (the reader skips the parts outside a tile).
 */
final class TestAreaWriter {

    static final int EXTENT = 4096;

    /** An area: rings of {lat, lon} points (the first the outline, the next ones holes) and its values. */
    record Area(List<double[][]> rings, Map<String, Object> values) {

        static Area box(double south, double west, double north, double east, Map<String, Object> values) {
            return new Area(List.<double[][]>of(new double[][] {{south, west}, {south, east}, {north, east}, {north, west}}), values);
        }
    }

    static void write(Path dir, List<Area> areas) throws IOException {
        write(dir, areas, true);
    }

    /** @param eea the build held the EEA data (areas.sources.json) */
    static void write(Path dir, List<Area> areas, boolean eea) throws IOException {
        write(dir, areas, eea, List.of());
    }

    /** @param national the countries with official national data in the build (areas.sources.json) */
    static void write(Path dir, List<Area> areas, boolean eea, List<String> national) throws IOException {
        int z = ProtectedData.ZOOM;
        Map<Long, List<Area>> byTile = new TreeMap<>();
        for (Area a : areas) {
            double s = 90, w = 180, n = -90, e = -180;
            for (double[] p : a.rings().get(0)) {
                s = Math.min(s, p[0]);
                n = Math.max(n, p[0]);
                w = Math.min(w, p[1]);
                e = Math.max(e, p[1]);
            }
            for (int tx = (int) gx(w, z); tx <= (int) gx(e, z); tx++) {
                for (int ty = (int) gy(n, z); ty <= (int) gy(s, z); ty++) {
                    byTile.computeIfAbsent(com.weshape.backend.wind.TileIndex.key(z, tx, ty), k -> new ArrayList<>()).add(a);
                }
            }
        }
        Path out = dir.resolve("protected/tiles");
        Files.createDirectories(out);
        ByteArrayOutputStream pack = new ByteArrayOutputStream();
        ByteArrayOutputStream index = new ByteArrayOutputStream();
        index.write(ByteBuffer.allocate(12).put("WSTI".getBytes()).putInt(1).putInt(byTile.size()).array());
        for (var e : byTile.entrySet()) {
            long key = e.getKey();
            int tx = (int) ((key >>> 24) & 0xffffff);
            int ty = (int) (key & 0xffffff);
            byte[] tile = gzip(tile(e.getValue(), z, tx, ty));
            index.write(ByteBuffer.allocate(20).putLong(key).putLong(pack.size()).putInt(tile.length).array());
            pack.write(tile);
        }
        Files.write(out.resolve("areas.tiles"), pack.toByteArray());
        Files.write(out.resolve("areas.index"), index.toByteArray());
        Files.writeString(out.resolve("areas.sources.json"), "{\n \"eea\": " + eea + ",\n \"national\": ["
                + String.join(", ", national.stream().map(c -> "\"" + c + "\"").toList()) + "],\n \"openstreetmap\": {}\n}");
    }

    static double gx(double lon, int z) {
        return (lon + 180) / 360 * (1 << z);
    }

    static double gy(double lat, int z) {
        double r = Math.toRadians(lat);
        return (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << z);
    }

    static byte[] tile(List<Area> areas, int z, int tx, int ty) {
        Map<String, Integer> keys = new LinkedHashMap<>();
        Map<Object, Integer> values = new LinkedHashMap<>();
        ByteArrayOutputStream features = new ByteArrayOutputStream();
        for (Area a : areas) {
            List<Integer> tags = new ArrayList<>();
            for (var v : a.values().entrySet()) {
                tags.add(keys.computeIfAbsent(v.getKey(), k -> keys.size()));
                tags.add(values.computeIfAbsent(v.getValue(), k -> values.size()));
            }
            List<Integer> geom = new ArrayList<>();
            int cx = 0;
            int cy = 0;
            for (double[][] ring : a.rings()) {
                for (int i = 0; i < ring.length; i++) {
                    int x = (int) Math.round((gx(ring[i][1], z) - tx) * EXTENT);
                    int y = (int) Math.round((gy(ring[i][0], z) - ty) * EXTENT);
                    if (i == 0) {
                        geom.add(1 | (1 << 3));
                    } else if (i == 1) {
                        geom.add(2 | ((ring.length - 1) << 3));
                    }
                    geom.add(zig(x - cx));
                    geom.add(zig(y - cy));
                    cx = x;
                    cy = y;
                }
                geom.add(7 | (1 << 3));
            }
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            packed(f, 2, tags);
            varint(f, 3 << 3);
            varint(f, 3);
            packed(f, 4, geom);
            bytes(features, 2, f.toByteArray());
        }
        ByteArrayOutputStream layer = new ByteArrayOutputStream();
        varint(layer, 15 << 3);
        varint(layer, 2);
        bytes(layer, 1, ProtectedData.LAYER.getBytes(StandardCharsets.UTF_8));
        layer.writeBytes(features.toByteArray());
        for (String k : keys.keySet()) {
            bytes(layer, 3, k.getBytes(StandardCharsets.UTF_8));
        }
        for (Object v : values.keySet()) {
            ByteArrayOutputStream val = new ByteArrayOutputStream();
            if (v instanceof String s) {
                bytes(val, 1, s.getBytes(StandardCharsets.UTF_8));
            } else {
                varint(val, (3 << 3) | 1);
                val.writeBytes(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(((Number) v).doubleValue()).array());
            }
            bytes(layer, 4, val.toByteArray());
        }
        varint(layer, 5 << 3);
        varint(layer, EXTENT);
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        bytes(t, 3, layer.toByteArray());
        return t.toByteArray();
    }

    private static int zig(int n) {
        return (n << 1) ^ (n >> 31);
    }

    private static void packed(ByteArrayOutputStream out, int field, List<Integer> ints) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int i : ints) {
            varint(b, i & 0xffffffffL);
        }
        bytes(out, field, b.toByteArray());
    }

    private static void bytes(ByteArrayOutputStream out, int field, byte[] data) {
        varint(out, ((long) field << 3) | 2);
        varint(out, data.length);
        out.writeBytes(data);
    }

    private static void varint(ByteArrayOutputStream out, long v) {
        while ((v & ~0x7fL) != 0) {
            out.write((int) ((v & 0x7f) | 0x80));
            v >>>= 7;
        }
        out.write((int) v);
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(data);
        }
        return out.toByteArray();
    }
}
