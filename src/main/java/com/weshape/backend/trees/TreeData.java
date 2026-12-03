package com.weshape.backend.trees;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.weshape.backend.building.BuildingData;
import com.weshape.backend.building.BuildingsAt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The single trees mapped around a place, from OpenStreetMap through the Overpass API (free, no
 * key, fair use). They cast shade like the buildings (Gál Timea, 2026-11-29). When Overpass cannot be
 * reached the answer is simply no trees: the person can still mark them.
 */
@Service
public class TreeData {

    private static final Logger log = LoggerFactory.getLogger(TreeData.class);

    public static final String DEFAULT_URL = "https://overpass-api.de/api/interpreter";
    public static final String ATTRIBUTION = "Trees: © <a href=\"https://www.openstreetmap.org/copyright\" "
            + "target=\"_blank\" rel=\"noopener\">OpenStreetMap</a> contributors";

    /** How far around the place trees are read, m: the same as the buildings. */
    public static final int NEAR_M = 50;
    /** At most this many (a park could hold hundreds). */
    public static final int MAX_TREES = 60;
    private static final int CACHE_SIZE = 500;
    private static final Pattern METRES = Pattern.compile("^\\s*([0-9]+(?:[.,][0-9]+)?)\\s*(m)?\\s*$");

    /** A mapped tree and a tree top closer than this are the same tree, m. */
    static final double SAME_TREE_M = 4.0;

    private final CanopyData canopy;
    private final ObjectProvider<BuildingData> buildings;
    private final boolean enabled;
    private final String url;
    private final Duration timeout;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, TreesNear> cache = new LinkedHashMap<>(64, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, TreesNear> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    @Autowired
    public TreeData(CanopyData canopy,
                    ObjectProvider<BuildingData> buildings,
                    @Value("${weshape.trees.overpass.enabled:true}") boolean enabled,
                    @Value("${weshape.trees.overpass.url:" + DEFAULT_URL + "}") String url,
                    @Value("${weshape.trees.overpass.timeout-seconds:15}") long timeoutSeconds) {
        this.canopy = canopy;
        this.buildings = buildings;
        this.enabled = enabled;
        this.url = url;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.http = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    /** For tests: OpenStreetMap only, no canopy map, no buildings. */
    TreeData(boolean enabled, String url, long timeoutSeconds) {
        this(new CanopyData(false, (com.weshape.backend.wind.RangeSource) null), null, enabled, url, timeoutSeconds);
    }

    /**
     * The trees around a place: the mapped ones, then the tree tops from the canopy height map
     * that are not one of them and not on a building. A mapped tree without a height takes the
     * height of the tree top at its place.
     */
    public TreesNear near(double lat, double lon) {
        TreesNear mapped = mapped(lat, lon);
        List<CanopyData.Crown> crowns = canopy == null ? List.of() : canopy.crowns(lat, lon, NEAR_M);
        if (crowns.isEmpty()) return mapped;
        List<Footprint> footprints = footprints(lat, lon);
        List<TreesNear.Tree> trees = new ArrayList<>();
        List<CanopyData.Crown> used = new ArrayList<>();
        for (TreesNear.Tree t : mapped.trees()) {
            CanopyData.Crown same = nearest(crowns, t.lat(), t.lon());
            if (same != null) used.add(same);
            trees.add(t.heightM() == null && same != null
                    ? new TreesNear.Tree(t.id(), t.lat(), t.lon(), (double) same.heightM(), t.distanceM(), t.source())
                    : t);
        }
        for (CanopyData.Crown c : crowns) {
            if (used.contains(c)) continue;
            if (footprints.stream().anyMatch(f -> f.contains(c.lat(), c.lon()))) continue;
            trees.add(new TreesNear.Tree(
                    String.format(Locale.ROOT, "sat-%.6f,%.6f", c.lat(), c.lon()), c.lat(), c.lon(),
                    (double) c.heightM(), Math.round(distanceM(lat, lon, c.lat(), c.lon()) * 10) / 10.0, "satellite"));
        }
        trees.sort(Comparator.comparingDouble(TreesNear.Tree::distanceM));
        return new TreesNear(trees.size() > MAX_TREES ? List.copyOf(trees.subList(0, MAX_TREES)) : List.copyOf(trees),
                mapped.trees().isEmpty() ? CanopyData.ATTRIBUTION : ATTRIBUTION + "; " + CanopyData.ATTRIBUTION);
    }

    private static CanopyData.Crown nearest(List<CanopyData.Crown> crowns, double lat, double lon) {
        CanopyData.Crown best = null;
        double bestD = SAME_TREE_M;
        for (CanopyData.Crown c : crowns) {
            double d = distanceM(lat, lon, c.lat(), c.lon());
            if (d <= bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /** A building outline, to leave out tree tops on roofs. */
    private record Footprint(List<double[]> ring) {
        boolean contains(double lat, double lon) {
            boolean inside = false;
            for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
                double xi = ring.get(i)[0], yi = ring.get(i)[1], xj = ring.get(j)[0], yj = ring.get(j)[1];
                if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside;
            }
            return inside;
        }
    }

    private List<Footprint> footprints(double lat, double lon) {
        BuildingData data = buildings == null ? null : buildings.getIfAvailable();
        if (data == null || !data.available()) return List.of();
        try {
            BuildingsAt at = data.at(lat, lon);
            List<Footprint> out = new ArrayList<>();
            if (at.building() != null) out.add(new Footprint(at.building().outline()));
            for (BuildingsAt.Building b : at.nearby()) out.add(new Footprint(b.outline()));
            return out;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** The trees mapped in OpenStreetMap around a place. */
    TreesNear mapped(double lat, double lon) {
        if (!enabled) return new TreesNear(List.of(), ATTRIBUTION);
        String key = String.format(Locale.ROOT, "%.5f,%.5f", lat, lon);
        synchronized (cache) {
            TreesNear hit = cache.get(key);
            if (hit != null) return hit;
        }
        String query = String.format(Locale.ROOT,
                "[out:json][timeout:10];node(around:%d,%.6f,%.6f)[natural=tree];out body %d;",
                NEAR_M, lat, lon, MAX_TREES * 3);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(timeout)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("User-Agent", "WeShapeEnergy/1.0 (renewable energy assessment)")
                    .POST(HttpRequest.BodyPublishers.ofString("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Overpass answered {} for trees at {}", response.statusCode(), key);
                return new TreesNear(List.of(), ATTRIBUTION);
            }
            TreesNear found = parse(response.body(), lat, lon);
            synchronized (cache) {
                cache.put(key, found);
            }
            return found;
        } catch (IOException e) {
            log.warn("Overpass could not be reached for trees at {}: {}", key, e.getMessage());
            return new TreesNear(List.of(), ATTRIBUTION);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new TreesNear(List.of(), ATTRIBUTION);
        }
    }

    /** Reads Overpass's JSON: the trees within {@link #NEAR_M} m, nearest first. */
    TreesNear parse(String body, double lat, double lon) throws IOException {
        JsonNode root = json.readTree(body);
        List<TreesNear.Tree> trees = new ArrayList<>();
        for (JsonNode e : root.path("elements")) {
            if (!"node".equals(e.path("type").asText()) || !e.has("lat") || !e.has("lon")) continue;
            double tLat = e.get("lat").asDouble(), tLon = e.get("lon").asDouble();
            double d = distanceM(lat, lon, tLat, tLon);
            if (d > NEAR_M) continue;
            trees.add(new TreesNear.Tree("osm-n" + e.path("id").asLong(), tLat, tLon,
                    metres(e.path("tags").path("height").asText(null)), Math.round(d * 10) / 10.0, "osm"));
        }
        trees.sort(Comparator.comparingDouble(TreesNear.Tree::distanceM));
        return new TreesNear(trees.size() > MAX_TREES ? List.copyOf(trees.subList(0, MAX_TREES)) : List.copyOf(trees),
                ATTRIBUTION);
    }

    /** A height tag in metres ("12", "12.5 m", "12,5"); anything else (feet, text) is left out. */
    static Double metres(String tag) {
        if (tag == null) return null;
        Matcher m = METRES.matcher(tag);
        if (!m.matches()) return null;
        double v = Double.parseDouble(m.group(1).replace(',', '.'));
        return v > 0 && v <= 150 ? v : null;
    }

    static double distanceM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6_371_000, p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }
}
