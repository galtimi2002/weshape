package com.weshape.backend.protect;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the polygons of one Mapbox Vector Tile (protobuf, already unzipped) with their values, strings or numbers:
 * what the protected-area tiles hold (tool/protected_build.py). Every ring of a feature is kept; whether a place is
 * inside is the even-odd rule over all of them, which also handles holes and several parts.
 */
final class AreaTile {

    /** A polygon feature: its rings (x0, y0, x1, y1, ... in tile units, closed) and its values. */
    record Feature(List<int[]> rings, Map<String, Object> values) {

        String text(String key) {
            Object v = values.get(key);
            return v == null ? null : v instanceof Double d && d == Math.rint(d) ? String.valueOf(d.longValue()) : v.toString();
        }

        double number(String key) {
            return values.get(key) instanceof Double d ? d : Double.NaN;
        }
    }

    record Layer(String name, int extent, List<Feature> features) {
    }

    private final byte[] buf;
    private int pos;
    private final int end;

    private AreaTile(byte[] buf, int pos, int end) {
        this.buf = buf;
        this.pos = pos;
        this.end = end;
    }

    /** The named layer of the tile, or null when the tile has no such layer. */
    static Layer layer(byte[] tile, String name) throws IOException {
        AreaTile r = new AreaTile(tile, 0, tile.length);
        while (r.pos < r.end) {
            long key = r.varint();
            if ((key >>> 3) == 3 && (key & 7) == 2) {
                Layer layer = r.sub().readLayer(name);
                if (layer != null) {
                    return layer;
                }
            } else {
                r.skip((int) (key & 7));
            }
        }
        return null;
    }

    private Layer readLayer(String wanted) throws IOException {
        String name = null;
        int extent = 4096;
        List<String> keys = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        while (pos < end) {
            long key = varint();
            int field = (int) (key >>> 3);
            int wire = (int) (key & 7);
            if (field == 1 && wire == 2) {
                name = string();
            } else if (field == 2 && wire == 2) {
                int len = (int) varint();
                spans.add(new int[] {pos, pos + len});
                pos += len;
            } else if (field == 3 && wire == 2) {
                keys.add(string());
            } else if (field == 4 && wire == 2) {
                values.add(sub().readValue());
            } else if (field == 5 && wire == 0) {
                extent = (int) varint();
            } else {
                skip(wire);
            }
        }
        if (name == null || !name.equals(wanted)) {
            return null;
        }
        List<Feature> features = new ArrayList<>();
        for (int[] span : spans) {
            Feature f = new AreaTile(buf, span[0], span[1]).readFeature(keys, values);
            if (f != null) {
                features.add(f);
            }
        }
        return new Layer(name, extent, features);
    }

    private Object readValue() throws IOException {
        Object v = null;
        while (pos < end) {
            long key = varint();
            int field = (int) (key >>> 3);
            int wire = (int) (key & 7);
            switch (field) {
                case 1 -> v = string();
                case 2 -> v = (double) Float.intBitsToFloat(fixed32());
                case 3 -> v = Double.longBitsToDouble(fixed64());
                case 4, 5 -> v = (double) varint();
                case 6 -> {
                    long z = varint();
                    v = (double) ((z >>> 1) ^ -(z & 1));
                }
                case 7 -> v = varint() != 0 ? 1.0 : 0.0;
                default -> skip(wire);
            }
        }
        return v;
    }

    private Feature readFeature(List<String> keys, List<Object> values) throws IOException {
        int[] tags = new int[0];
        int[] geometry = new int[0];
        int type = 0;
        while (pos < end) {
            long key = varint();
            int field = (int) (key >>> 3);
            int wire = (int) (key & 7);
            if (field == 2 && wire == 2) {
                tags = sub().packed();
            } else if (field == 3 && wire == 0) {
                type = (int) varint();
            } else if (field == 4 && wire == 2) {
                geometry = sub().packed();
            } else {
                skip(wire);
            }
        }
        if (type != 3) {
            return null; // only polygons
        }
        Map<String, Object> props = new HashMap<>();
        for (int i = 0; i + 1 < tags.length; i += 2) {
            if (tags[i] < keys.size() && tags[i + 1] < values.size() && values.get(tags[i + 1]) != null) {
                props.put(keys.get(tags[i]), values.get(tags[i + 1]));
            }
        }
        List<int[]> rings = new ArrayList<>();
        int x = 0;
        int y = 0;
        int i = 0;
        int[] ring = null;
        int n = 0;
        while (i < geometry.length) {
            int cmd = geometry[i] & 7;
            int count = geometry[i] >>> 3;
            i++;
            if (cmd == 7) { // close: back to the first point
                if (ring != null && n >= 6) {
                    ring = grow(ring, n + 2);
                    ring[n++] = ring[0];
                    ring[n++] = ring[1];
                    rings.add(Arrays.copyOf(ring, n));
                }
                ring = null;
                continue;
            }
            for (int k = 0; k < count && i + 1 < geometry.length; k++) {
                x += zigzag(geometry[i++]);
                y += zigzag(geometry[i++]);
                if (cmd == 1) {
                    ring = new int[16];
                    n = 0;
                }
                if (ring != null) {
                    ring = grow(ring, n + 2);
                    ring[n++] = x;
                    ring[n++] = y;
                }
            }
        }
        return rings.isEmpty() ? null : new Feature(rings, props);
    }

    private static int[] grow(int[] a, int size) {
        return size <= a.length ? a : Arrays.copyOf(a, Math.max(size, a.length * 2));
    }

    private static int zigzag(int n) {
        return (n >>> 1) ^ -(n & 1);
    }

    // ---- protobuf basics ----

    private AreaTile sub() throws IOException {
        int len = (int) varint();
        if (len < 0 || pos + len > end) {
            throw new IOException("broken vector tile");
        }
        AreaTile r = new AreaTile(buf, pos, pos + len);
        pos += len;
        return r;
    }

    private int[] packed() throws IOException {
        int[] out = new int[16];
        int n = 0;
        while (pos < end) {
            if (n == out.length) {
                out = Arrays.copyOf(out, n * 2);
            }
            out[n++] = (int) varint();
        }
        return Arrays.copyOf(out, n);
    }

    private String string() throws IOException {
        int len = (int) varint();
        if (len < 0 || pos + len > end) {
            throw new IOException("broken vector tile");
        }
        String s = new String(buf, pos, len, StandardCharsets.UTF_8);
        pos += len;
        return s;
    }

    private long varint() throws IOException {
        long result = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            if (pos >= end) {
                throw new IOException("broken vector tile");
            }
            byte b = buf[pos++];
            result |= (long) (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
        }
        throw new IOException("broken vector tile");
    }

    private int fixed32() throws IOException {
        if (pos + 4 > end) {
            throw new IOException("broken vector tile");
        }
        int v = (buf[pos] & 0xff) | (buf[pos + 1] & 0xff) << 8 | (buf[pos + 2] & 0xff) << 16 | (buf[pos + 3] & 0xff) << 24;
        pos += 4;
        return v;
    }

    private long fixed64() throws IOException {
        long lo = fixed32() & 0xffffffffL;
        long hi = fixed32() & 0xffffffffL;
        return lo | hi << 32;
    }

    private void skip(int wire) throws IOException {
        switch (wire) {
            case 0 -> varint();
            case 1 -> pos += 8;
            case 2 -> pos += (int) varint();
            case 5 -> pos += 4;
            default -> throw new IOException("broken vector tile");
        }
        if (pos > end) {
            throw new IOException("broken vector tile");
        }
    }
}
