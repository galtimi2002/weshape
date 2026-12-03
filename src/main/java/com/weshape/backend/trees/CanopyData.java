package com.weshape.backend.trees;

import com.weshape.backend.wind.CogFile;
import com.weshape.backend.wind.RangeSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Trees seen from above: the canopy height map by Meta and WRI (CHMv2, 2026, about 1.2 m per pixel,
 * CC BY 4.0), an open bucket of cloud-optimised GeoTIFFs, one per zoom-10 map square
 * ({@code chm/<quadkey>.tif}, Web Mercator, 8-bit, metres). Only the few 512-pixel blocks around
 * a place are read. The tops of the trees (the highest point of each crown) become single
 * trees with their heights (Gál Timea, 2026-11-29): trees the map has not been told about.
 */
@Service
public class CanopyData {

    private static final Logger log = LoggerFactory.getLogger(CanopyData.class);

    public static final String DEFAULT_URL =
            "https://dataforgood-fb-data.s3.amazonaws.com/forests/v2/global/dinov3_global_chm_v2_ml3/";
    public static final String ATTRIBUTION = "Tree heights: <a href=\"https://registry.opendata.aws/dataforgood-fb-forestsv2/\" "
            + "target=\"_blank\" rel=\"noopener\">Meta and WRI canopy height maps</a> (CC BY 4.0)";

    /** At most 3 m is a hedge or a bush, not a tree that shades (Gál Timea, 2026-11-29: only taller than 3 m). */
    public static final int MIN_TREE_M = 4;
    /** A crown's top is the highest point within this, m. */
    static final double TOP_RADIUS_M = 2.0;
    /** Two tops closer than this are one tree, m. */
    static final double MIN_SPACING_M = 3.5;
    private static final int ZOOM = 10;
    private static final double EARTH = 6_378_137.0;
    private static final int FILES_KEPT = 16;
    private static final int ANSWERS_KEPT = 500;

    /** A tree top: where it is and how tall. */
    public record Crown(double lat, double lon, int heightM) {
    }

    private final boolean enabled;
    private final RangeSource source;
    private final Map<String, CogFile> files = new LinkedHashMap<>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CogFile> eldest) {
            return size() > FILES_KEPT;
        }
    };
    private final Map<String, List<Crown>> answers = new LinkedHashMap<>(64, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Crown>> eldest) {
            return size() > ANSWERS_KEPT;
        }
    };

    @Autowired
    public CanopyData(@Value("${weshape.trees.canopy.enabled:true}") boolean enabled,
                      @Value("${weshape.trees.canopy.url:" + DEFAULT_URL + "}") String url) {
        this(enabled, new HttpRangeSource(url));
    }

    CanopyData(boolean enabled, RangeSource source) {
        this.enabled = enabled;
        this.source = source;
    }

    /** The tree tops within [radiusM] of a place, nearest first; none when the map cannot be read. */
    public List<Crown> crowns(double lat, double lon, double radiusM) {
        if (!enabled) return List.of();
        String answerKey = String.format(Locale.ROOT, "%.5f,%.5f,%.0f", lat, lon, radiusM);
        synchronized (answers) {
            List<Crown> hit = answers.get(answerKey);
            if (hit != null) return hit;
        }
        List<Crown> found;
        try {
            found = read(lat, lon, radiusM);
        } catch (FileNotFoundException e) {
            found = List.of(); // no canopy map for that square (sea, or not covered)
        } catch (IOException | RuntimeException e) {
            log.warn("Canopy heights could not be read at {}: {}", answerKey, e.getMessage());
            return List.of();
        }
        synchronized (answers) {
            answers.put(answerKey, found);
        }
        return found;
    }

    private List<Crown> read(double lat, double lon, double radiusM) throws IOException {
        CogFile cog = file("chm/" + quadkey(lat, lon, ZOOM) + ".tif");
        CogFile.Level level = cog.levels().get(0);
        double x = EARTH * Math.toRadians(lon);
        double y = EARTH * Math.log(Math.tan(Math.PI / 4 + Math.toRadians(lat) / 2));
        double scale = Math.cos(Math.toRadians(lat)); // ground metres per Mercator metre
        double groundPixel = level.pixelX() * scale;
        int half = (int) Math.ceil(radiusM / groundPixel) + 3;
        int col0 = (int) Math.floor((x - level.originX()) / level.pixelX()) - half;
        int row0 = (int) Math.floor((level.originY() - y) / level.pixelY()) - half;
        int size = half * 2 + 1;
        int[][] grid = new int[size][size];
        Map<Long, byte[]> tiles = new HashMap<>();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                int col = col0 + c, row = row0 + r;
                if (col < 0 || row < 0 || col >= level.width() || row >= level.height()) continue;
                int tx = col / level.tileWidth(), ty = row / level.tileHeight();
                long id = CogFile.tileId(0, tx, ty);
                byte[] tile = tiles.containsKey(id) ? tiles.get(id) : cog.readTile(0, tx, ty);
                tiles.putIfAbsent(id, tile);
                if (tile == null) continue;
                int v = tile[(row % level.tileHeight()) * level.tileWidth() + col % level.tileWidth()] & 0xff;
                grid[r][c] = v == cog.nodata() ? 0 : v;
            }
        }
        List<Crown> out = new ArrayList<>();
        for (int[] top : tops(grid, groundPixel)) {
            double px = level.originX() + (col0 + top[1] + 0.5) * level.pixelX();
            double py = level.originY() - (row0 + top[0] + 0.5) * level.pixelY();
            double tLon = Math.toDegrees(px / EARTH);
            double tLat = Math.toDegrees(2 * Math.atan(Math.exp(py / EARTH)) - Math.PI / 2);
            if (TreeData.distanceM(lat, lon, tLat, tLon) <= radiusM) out.add(new Crown(tLat, tLon, top[2]));
        }
        out.sort(Comparator.comparingDouble(t -> TreeData.distanceM(lat, lon, t.lat(), t.lon())));
        return List.copyOf(out);
    }

    /**
     * The tree tops in a grid of heights (m, row by row): points at least {@link #MIN_TREE_M}
     * high that are the highest within {@link #TOP_RADIUS_M}, the tallest kept first and any
     * other within {@link #MIN_SPACING_M} of one dropped. Each is {row, column, height}.
     */
    static List<int[]> tops(int[][] grid, double groundPixel) {
        int reach = Math.max(1, (int) Math.round(TOP_RADIUS_M / groundPixel));
        List<int[]> candidates = new ArrayList<>();
        for (int r = 0; r < grid.length; r++) {
            for (int c = 0; c < grid[r].length; c++) {
                int v = grid[r][c];
                if (v < MIN_TREE_M) continue;
                boolean top = true;
                for (int dr = -reach; dr <= reach && top; dr++) {
                    for (int dc = -reach; dc <= reach; dc++) {
                        int rr = r + dr, cc = c + dc;
                        if (rr < 0 || cc < 0 || rr >= grid.length || cc >= grid[rr].length) continue;
                        if (grid[rr][cc] > v) {
                            top = false;
                            break;
                        }
                    }
                }
                if (top) candidates.add(new int[] {r, c, v});
            }
        }
        candidates.sort((a, b) -> b[2] - a[2]);
        double spacing = MIN_SPACING_M / groundPixel;
        List<int[]> kept = new ArrayList<>();
        for (int[] t : candidates) {
            boolean near = false;
            for (int[] k : kept) {
                double dr = t[0] - k[0], dc = t[1] - k[1];
                if (dr * dr + dc * dc < spacing * spacing) {
                    near = true;
                    break;
                }
            }
            if (!near) kept.add(t);
        }
        return kept;
    }

    /** The Bing-style quadkey of the map square at [zoom] that holds a place. */
    static String quadkey(double lat, double lon, int zoom) {
        int n = 1 << zoom;
        double latRad = Math.toRadians(lat);
        int x = (int) Math.floor((lon + 180) / 360 * n);
        int y = (int) Math.floor((1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2 * n);
        x = Math.min(Math.max(x, 0), n - 1);
        y = Math.min(Math.max(y, 0), n - 1);
        StringBuilder key = new StringBuilder();
        for (int i = zoom; i > 0; i--) {
            int mask = 1 << (i - 1), digit = 0;
            if ((x & mask) != 0) digit += 1;
            if ((y & mask) != 0) digit += 2;
            key.append(digit);
        }
        return key.toString();
    }

    private CogFile file(String key) throws IOException {
        synchronized (files) {
            CogFile hit = files.get(key);
            if (hit != null) return hit;
        }
        CogFile cog = new CogFile(source, key);
        synchronized (files) {
            files.put(key, cog);
        }
        return cog;
    }
}
