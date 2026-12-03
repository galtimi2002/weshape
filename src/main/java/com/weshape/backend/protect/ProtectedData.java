package com.weshape.backend.protect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.wind.RangeSource;
import com.weshape.backend.wind.RangeSources;
import com.weshape.backend.wind.TileIndex;
import com.weshape.backend.wind.WindData.ByteCache;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Protected areas around a place (Gál Timea, 2026-12-01): is it inside one, or within {@value #NEAR_M} m of one?
 * The areas are vector tiles at zoom {@value #ZOOM} built by the "Build protected areas" workflow
 * (tool/protected_build.py) and kept in the same R2 bucket as the wind data under protected/tiles/:
 * <ul>
 *   <li>Natura 2000, end 2024 (EEA, CC BY 4.0): source 0;</li>
 *   <li>Nationally designated areas (NatDA, formerly CDDA), July 2026 (EEA, CC BY 4.0): source 1;</li>
 *   <li>OpenStreetMap protected areas, through Overture Maps (ODbL): source 2;</li>
 *   <li>official national data outside Europe ({@link #NATIONALS}), e.g. PAD-US in the USA: source 3 on.</li>
 * </ul>
 * In a country with official national data in the build, only that data counts, and the check is complete.
 * In the countries the EEA data covers in full, only the EEA data counts; elsewhere OpenStreetMap is used too, and
 * the check is marked as possibly incomplete. Each area is strict (s = 2: Natura 2000, national parks, nature
 * reserves...) or a landscape protection (s = 1: IUCN category V or VI, which often allows building).
 * <p>
 * Each build goes into its own folder (protected/builds/&lt;time&gt;/), and protected/current.json points at it
 * ({"dir": ...}); every {@value #REFRESH_HOURS} hours this looks at the pointer and switches to a new folder, so a
 * rebuild needs no restart (Gál Timea, 2026-12-03). Without the pointer the old place (protected/tiles/) is read.
 * The build writes which sources it holds to areas.sources.json ("eea": true/false, "national", "labels": the
 * source line of each part, with its version). Built without the EEA data
 * (the EEA server was down, 2026-12-03), or without that file, OpenStreetMap counts everywhere and every check is
 * marked as possibly incomplete.
 */
@Component
public class ProtectedData {

    private static final Logger log = LoggerFactory.getLogger(ProtectedData.class);

    public static final String LAYER = "areas";
    public static final int ZOOM = 10;
    /** "Near": closer than this to an area. */
    public static final double NEAR_M = 1000;
    public static final String SOURCE_EEA = "Natura 2000 (end 2024) and Nationally designated areas (July 2026), "
            + "European Environment Agency (CC BY 4.0)";
    public static final String SOURCE_OSM = "© OpenStreetMap contributors (ODbL), through Overture Maps";

    /** The EU and the other countries whose protected areas the EEA data holds in full. */
    static final Set<String> EEA_FULL = Set.of("AT", "BE", "BG", "HR", "CY", "CZ", "DK", "FI", "FR", "DE", "GR",
            "HU", "IT", "LV", "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE",
            "IS", "LI", "NO", "CH", "AL", "BA", "ME", "MK", "RS", "XK");
    /** The EEA may not show some of these countries' national areas (EE, IE: Natura 2000 is complete). */
    static final Set<String> EEA_PARTIAL = Set.of("EE", "IE", "TR");

    private static final long RETRY_AFTER_MS = 5 * 60 * 1000;
    private static final double EARTH_CIRCUMFERENCE_M = 40_075_016.686;

    public enum Source { NATURA_2000, NATIONAL, OPENSTREETMAP, COUNTRY }

    /**
     * Official national protected-area data outside Europe (Gál Timea, 2026-12-03): its source number in the tiles, the
     * country (ISO code) and the source line of the report. Built by tool/protected_build.py; the build lists the
     * countries it holds in areas.sources.json ("national").
     */
    public record National(int src, String country, String source) {
    }

    public static final List<National> NATIONALS = List.of(
            new National(3, "US", "Protected Areas Database of the United States (PAD-US) 4.1, "
                    + "U.S. Geological Survey (public domain)"),
            new National(4, "CA", "Canadian Protected and Conserved Areas Database (CPCAD), Environment and Climate "
                    + "Change Canada. Contains information licensed under the Open Government Licence – Canada"),
            new National(5, "AU", "Collaborative Australian Protected Areas Database (CAPAD), © Commonwealth of "
                    + "Australia (DCCEEW), CC BY 4.0"));

    /**
     * One protected area at or near the place.
     *
     * @param strict    true for Natura 2000, national parks, nature reserves and the like; false for a landscape
     *                  protection (IUCN V/VI), where building is often allowed
     * @param distanceM 0 when the place is inside
     */
    public record Area(String name, String code, Source source, boolean strict, boolean inside, int distanceM) {
    }

    /**
     * @param inside   the areas the place is in
     * @param near     the areas within {@value #NEAR_M} m that the place is not in, nearest first
     * @param complete false where the data may miss areas (outside the countries the EEA covers in full, or
     *                 everywhere when the build has no EEA data)
     * @param eea      the EEA data was part of the check
     * @param national the source line of the official national data used instead (PAD-US...), or null
     * @param eeaSource the source line of the EEA data, with its versions ({@link #SOURCE_EEA} when not known)
     */
    public record Check(List<Area> inside, List<Area> near, boolean complete, boolean eea, String national,
                        String eeaSource) {

        public Check(List<Area> inside, List<Area> near, boolean complete) {
            this(inside, near, complete, true, null);
        }

        public Check(List<Area> inside, List<Area> near, boolean complete, boolean eea) {
            this(inside, near, complete, eea, null);
        }

        public Check(List<Area> inside, List<Area> near, boolean complete, boolean eea, String national) {
            this(inside, near, complete, eea, national, SOURCE_EEA);
        }

        /** The place is in a strict protected area. */
        public Area strictInside() {
            return inside.stream().filter(Area::strict).findFirst().orElse(null);
        }
    }

    static final int REFRESH_HOURS = 6;
    private static final long REFRESH_MS = REFRESH_HOURS * 60 * 60 * 1000L;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * What a build's areas.sources.json says: the EEA data is in it, the countries with official national data, and
     * the source line of each part ("EEA", "US"...), with its version.
     */
    record Sources(boolean eea, Set<String> national, Map<String, String> labels) {
        static final Sources NONE = new Sources(false, Set.of(), Map.of());

        static Sources parse(byte[] json) {
            try {
                JsonNode j = MAPPER.readTree(json);
                Set<String> national = new java.util.HashSet<>();
                j.path("national").forEach(n -> national.add(n.asText().toUpperCase()));
                Map<String, String> labels = new java.util.HashMap<>();
                j.path("labels").fields().forEachRemaining(e -> labels.put(e.getKey(), e.getValue().asText()));
                return new Sources(j.path("eea").asBoolean(false), Set.copyOf(national), Map.copyOf(labels));
            } catch (IOException e) {
                return NONE;
            }
        }
    }

    /** The loaded build: its folder, its tile index and its sources. */
    private record Loaded(String dir, TileIndex index, Sources sources) {
    }

    private final RangeSource source;
    private final String prefix;
    private final String pointer;
    private final ByteCache cache = new ByteCache(16L * 1024 * 1024);
    private volatile Loaded loaded;
    /** When the pointer was last looked at. */
    private volatile long checkedAt;

    @Autowired
    public ProtectedData(
            @Value("${weshape.wind.r2.account-id:}") String accountId,
            @Value("${weshape.wind.r2.bucket:}") String bucket,
            @Value("${weshape.wind.r2.access-key-id:}") String accessKey,
            @Value("${weshape.wind.r2.secret-access-key:}") String secretKey,
            @Value("${weshape.wind.local-dir:}") String localDir,
            @Value("${weshape.protected.prefix:protected/tiles/}") String prefix) {
        this(RangeSources.configured(accountId, bucket, accessKey, secretKey, localDir), prefix);
    }

    public ProtectedData(RangeSource source, String prefix) {
        this.source = source;
        this.prefix = prefix;
        String parent = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
        this.pointer = parent.contains("/") ? parent.substring(0, parent.lastIndexOf('/') + 1) + "current.json"
                : "current.json";
        if (source != null) {
            Thread.ofVirtual().name("protected-warm-up").start(this::loaded);
        }
    }

    /** True when the protected-area tiles can be read. */
    public boolean available() {
        return loaded() != null;
    }

    /** The protected areas at and within {@value #NEAR_M} m of the place, for a home in this country (ISO code). */
    public Check check(double lat, double lon, String country) {
        Loaded l = require();
        Sources built = l.sources();
        String c = country == null ? "" : country.toUpperCase();
        boolean withEea = built.eea();
        National nat = built.national().contains(c)
                ? NATIONALS.stream().filter(x -> x.country().equals(c)).findFirst().orElse(null) : null;
        boolean eeaOnly = nat == null && withEea && EEA_FULL.contains(c);
        boolean complete = eeaOnly || nat != null;
        String natSource = nat == null ? null : built.labels().getOrDefault(c, nat.source());
        String eeaSource = built.labels().getOrDefault("EEA", SOURCE_EEA);
        if (Math.abs(lat) > 85) {
            return new Check(List.of(), List.of(), complete, withEea, natSource, eeaSource);
        }
        int n = 1 << ZOOM;
        double gx = (lon + 180) / 360 * n;
        double latRad = Math.toRadians(lat);
        double gy = (1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2 * n;
        double tileMeters = EARTH_CIRCUMFERENCE_M * Math.cos(latRad) / n;
        double r = NEAR_M / tileMeters;

        Map<String, double[]> best = new LinkedHashMap<>(); // key -> {inside 0/1, distance in tiles}
        Map<String, AreaTile.Feature> what = new LinkedHashMap<>();
        for (int ty = (int) Math.floor(gy - r); ty <= (int) Math.floor(gy + r); ty++) {
            if (ty < 0 || ty >= n) {
                continue;
            }
            for (int tx = (int) Math.floor(gx - r); tx <= (int) Math.floor(gx + r); tx++) {
                int wx = Math.floorMod(tx, n);
                AreaTile.Layer layer = decode(l, wx, ty);
                if (layer == null) {
                    continue;
                }
                double px = (gx - tx) * layer.extent();
                double py = (gy - ty) * layer.extent();
                boolean placeHere = (int) Math.floor(gx) == tx && (int) Math.floor(gy) == ty;
                for (AreaTile.Feature f : layer.features()) {
                    int src = (int) f.number("src");
                    if (nat != null ? src != nat.src() : eeaOnly && src == 2) {
                        continue;
                    }
                    boolean in = placeHere && inside(f, px, py);
                    double d = in ? 0 : distance(f, px, py, layer.extent()) / layer.extent();
                    if (!in && d > r) {
                        continue;
                    }
                    String key = src + "|" + f.text("c") + "|" + f.text("n");
                    double[] prev = best.get(key);
                    if (prev == null) {
                        best.put(key, new double[] {in ? 1 : 0, d});
                        what.put(key, f);
                    } else {
                        prev[0] = Math.max(prev[0], in ? 1 : 0);
                        prev[1] = Math.min(prev[1], d);
                    }
                }
            }
        }
        List<Area> inside = new ArrayList<>();
        List<Area> near = new ArrayList<>();
        for (var e : best.entrySet()) {
            AreaTile.Feature f = what.get(e.getKey());
            boolean in = e.getValue()[0] > 0;
            int src = (int) f.number("src");
            Source s = src == 0 ? Source.NATURA_2000 : src == 1 ? Source.NATIONAL
                    : src == 2 ? Source.OPENSTREETMAP : Source.COUNTRY;
            String name = f.text("n");
            Area a = new Area(name == null || name.isBlank() ? null : name, f.text("c"), s, f.number("s") >= 2, in,
                    in ? 0 : (int) Math.round(e.getValue()[1] * tileMeters));
            (in ? inside : near).add(a);
        }
        Comparator<Area> order = Comparator.comparing((Area a) -> !a.strict()).thenComparingInt(Area::distanceM)
                .thenComparing(a -> a.source().ordinal());
        inside.sort(order);
        near.sort(Comparator.comparingInt(Area::distanceM).thenComparing(order));
        return new Check(List.copyOf(inside), List.copyOf(near), complete, withEea, natSource, eeaSource);
    }

    /** The countries areas.sources.json lists under "national" (e.g. ["US"]). */
    static Set<String> nationals(byte[] sourcesJson) {
        return Sources.parse(sourcesJson).national();
    }

    /** True when areas.sources.json says the build holds the EEA data; false without the file. */
    static boolean hasEea(byte[] sourcesJson) {
        return Sources.parse(sourcesJson).eea();
    }

    /** Even-odd rule over all the rings: inside the outer ring and not in a hole. */
    static boolean inside(AreaTile.Feature f, double px, double py) {
        boolean in = false;
        for (int[] ring : f.rings()) {
            for (int i = 0, j = ring.length - 2; i < ring.length; j = i, i += 2) {
                double xi = ring[i], yi = ring[i + 1], xj = ring[j], yj = ring[j + 1];
                if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) {
                    in = !in;
                }
            }
        }
        return in;
    }

    /**
     * Shortest distance from the place to the area's edge, in tile units. The edges where the tile cut the area
     * (outside the tile, along its buffer) are not real borders and are skipped; the next tile has the real ones.
     */
    static double distance(AreaTile.Feature f, double px, double py, int extent) {
        double best = Double.MAX_VALUE;
        for (int[] ring : f.rings()) {
            for (int i = 0; i + 3 < ring.length; i += 2) {
                int ax = ring[i], ay = ring[i + 1], bx = ring[i + 2], by = ring[i + 3];
                if (cut(ax, bx, extent) && ax == bx || cut(ay, by, extent) && ay == by) {
                    continue;
                }
                best = Math.min(best, segment(px, py, ax, ay, bx, by));
            }
        }
        return best;
    }

    private static boolean cut(int a, int b, int extent) {
        return (a < 0 && b < 0) || (a > extent && b > extent);
    }

    private static double segment(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax;
        double dy = by - ay;
        double len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / len2));
        double cx = ax + t * dx - px;
        double cy = ay + t * dy - py;
        return Math.sqrt(cx * cx + cy * cy);
    }

    private AreaTile.Layer decode(Loaded l, int x, int y) {
        String key = l.dir() + ZOOM + "/" + x + "/" + y; // the folder in the key: no tiles of two builds mixed
        byte[] data = cache.get(key);
        if (data == null) {
            long[] at = l.index().find(ZOOM, x, y);
            if (at == null) {
                data = new byte[0];
            } else {
                try {
                    data = source.read(l.dir() + LAYER + ".tiles", at[0], (int) at[1]);
                } catch (IOException e) {
                    log.warn("Protected areas: tile {} unreadable: {}", key, e.getMessage());
                    throw new ProtectedUnavailableException();
                }
            }
            cache.put(key, data);
        }
        if (data.length == 0) {
            return null;
        }
        try {
            return AreaTile.layer(gunzip(data), LAYER);
        } catch (IOException e) {
            log.warn("Protected areas: tile {} unreadable: {}", key, e.getMessage());
            throw new ProtectedUnavailableException();
        }
    }

    static byte[] gunzip(byte[] data) throws IOException {
        if (data.length < 2 || (data[0] & 0xff) != 0x1f || (data[1] & 0xff) != 0x8b) {
            return data;
        }
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return in.readAllBytes();
        }
    }

    private Loaded require() {
        Loaded l = loaded();
        if (l == null) {
            throw new ProtectedUnavailableException();
        }
        return l;
    }

    /** Looks at the pointer for a new build again at the next check (for tests). */
    void refreshNow() {
        checkedAt = 0;
    }

    /**
     * The loaded build; at most every {@value #REFRESH_HOURS} hours (every 5 minutes while nothing is loaded) it looks
     * at protected/current.json and loads the folder it points at when that is new. A failed look keeps the build it
     * has and tries again after 5 minutes.
     */
    private Loaded loaded() {
        Loaded l = loaded;
        if (source == null) {
            return l;
        }
        long now = System.currentTimeMillis();
        if (l != null && now - checkedAt < REFRESH_MS) {
            return l; // the usual case, without waiting for the lock
        }
        synchronized (this) { // nothing loaded yet: wait for a load that is under way (the warm-up at start)
            l = loaded;
            if (checkedAt != 0 && now - checkedAt < (l == null ? RETRY_AFTER_MS : REFRESH_MS)) {
                return l;
            }
            checkedAt = now;
            String dir = prefix;
            try {
                dir = currentDir();
                if (l != null && l.dir().equals(dir)) {
                    return l;
                }
                TileIndex idx = TileIndex.parse(source.readAll(dir + LAYER + ".index"));
                Sources built;
                try {
                    built = Sources.parse(source.readAll(dir + LAYER + ".sources.json"));
                } catch (FileNotFoundException e) {
                    built = Sources.NONE;
                }
                Loaded next = new Loaded(dir, idx, built);
                loaded = next;
                if (l != null) {
                    cache.clear(); // the old build's tiles are not needed any more
                }
                log.info("Protected areas: {} tiles from {} ({}){}{}", idx.size(), source.describe(), dir,
                        built.eea() ? "" : ", without the EEA data",
                        built.national().isEmpty() ? "" : ", official national data: " + built.national());
            } catch (FileNotFoundException e) {
                if (l == null) {
                    log.info("Protected areas: no tiles yet ({}{}.index)", dir, LAYER);
                } else {
                    log.warn("Protected areas: {}{}.index not found; keeping {}", dir, LAYER, l.dir());
                    checkedAt = now - REFRESH_MS + RETRY_AFTER_MS;
                }
            } catch (IOException e) {
                log.warn("Protected areas: tile index unreadable: {}", e.getMessage());
                if (l != null) {
                    checkedAt = now - REFRESH_MS + RETRY_AFTER_MS;
                }
            }
            return loaded;
        }
    }

    /** The folder protected/current.json points at; the old place when there is no pointer yet. */
    private String currentDir() throws IOException {
        try {
            String dir = MAPPER.readTree(source.readAll(pointer)).path("dir").asText("");
            if (!dir.isEmpty()) {
                return dir.endsWith("/") ? dir : dir + "/";
            }
        } catch (FileNotFoundException e) {
            // no build with a pointer yet
        }
        return prefix;
    }

    /** The protected-area tiles cannot be read right now (not built yet, not configured, or unreachable). */
    public static class ProtectedUnavailableException extends RuntimeException {
        public ProtectedUnavailableException() {
            super("Protected area data is not available");
        }
    }
}
