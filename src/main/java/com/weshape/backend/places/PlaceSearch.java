package com.weshape.backend.places;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.weshape.backend.alerts.IncidentAlerts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Address search and place names through Geoapify (OpenStreetMap data; its free plan allows
 * commercial use with credit: Gál Timea, 2026-11-29, only what is allowed). The key stays here, never
 * in the browser. Answers come back in the shape the app already reads (GeoJSON features with
 * name, street, housenumber, district, city, county, state, country, countrycode, extent), so the
 * app does not depend on the provider.
 */
@Service
public class PlaceSearch {

    private static final Logger log = LoggerFactory.getLogger(PlaceSearch.class);

    public static final String DEFAULT_URL = "https://api.geoapify.com/v1/geocode";
    private static final int CACHE_SIZE = 2000;
    /** What Geoapify calls a settlement, roughly smallest first. */
    private static final Set<String> AREA_TYPES = Set.of("suburb", "district", "city", "county", "state", "country", "postcode");

    /** Where to raise the daily limit (Geoapify's dashboard). */
    static final String PLANS = "https://myprojects.geoapify.com";

    /** One subject for every incident, Gál Timea's pick (2026-11-29); the text says what happened. */
    static final String SUBJECT = "Geoapify: nem érhető el, nem működik a címkereső az appban";

    private final String key;
    private final String url;
    private final IncidentAlerts alerts;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, ObjectNode> cache = new LinkedHashMap<>(256, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ObjectNode> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    public PlaceSearch(@Value("${weshape.places.geoapify.key:}") String key,
                       @Value("${weshape.places.geoapify.url:" + DEFAULT_URL + "}") String url,
                       IncidentAlerts alerts) {
        this.key = key == null ? "" : key.trim();
        this.url = url;
        this.alerts = alerts;
    }

    public boolean available() {
        return !key.isEmpty();
    }

    /** Places matching what was typed, leaning towards [lat], [lon] when given. */
    public ObjectNode search(String text, String lang, Double lat, Double lon) {
        StringBuilder q = new StringBuilder("/autocomplete?format=json&limit=12&text=").append(enc(text));
        if (lang != null) q.append("&lang=").append(enc(lang));
        if (lat != null && lon != null) q.append(String.format(Locale.ROOT, "&bias=proximity:%.4f,%.4f", lon, lat));
        return features(q.toString(), false);
    }

    /** What is at a point; with [settlementOnly] just the village, town or city there. */
    public ObjectNode reverse(double lat, double lon, String lang, boolean settlementOnly) {
        StringBuilder q = new StringBuilder(String.format(Locale.ROOT, "/reverse?format=json&limit=1&lat=%.5f&lon=%.5f", lat, lon));
        if (lang != null) q.append("&lang=").append(enc(lang));
        return features(q.toString(), settlementOnly);
    }

    /** A country, with its extent. */
    public ObjectNode country(String name) {
        return features("/search?format=json&limit=1&type=country&text=" + enc(name), false);
    }

    private ObjectNode features(String query, boolean settlementOnly) {
        if (!available()) throw new PlacesUnavailableException("down", "Address search is not set up");
        String cacheKey = query + (settlementOnly ? "#s" : "");
        synchronized (cache) {
            ObjectNode hit = cache.get(cacheKey);
            if (hit != null) return hit;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url + query + "&apiKey=" + enc(key)))
                .timeout(Duration.ofSeconds(8)).GET().build();
        JsonNode body;
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 429) {
                // The day's requests are used up (or too many at once): people see a notice,
                // the team gets an email.
                // The emails go to Gál Timea, in Hungarian (2026-11-29).
                alerts.report("geoapify-limit", SUBJECT,
                        "A Geoapify nem válaszol a címkeresésekre (HTTP 429): elfogyott a csomag napi kerete, "
                                + "vagy túl sok keresés jött egyszerre.\n\n"
                                + "A felhasználók ezt látják: \"A címkereső most nem elérhető. Már dolgozunk rajta; "
                                + "addig kattints a helyedre a térképen.\" A térkép és a felmérés közben működik.\n\n"
                                + "Teendő: válts nagyobb (fizetős) csomagra itt: " + PLANS + "\n"
                                + "Ha nem teszel semmit, a keret holnap újraindul, és a kereső magától újra működik.");
                throw new PlacesUnavailableException("busy", "Address search is busy; try again later");
            }
            if (status == 400) {
                // Text it cannot read as a place (odd characters, nonsense): simply no matches,
                // not an incident.
                ObjectNode none = JsonNodeFactory.instance.objectNode();
                none.putArray("features");
                return none;
            }
            if (status == 401 || status == 403) {
                alerts.report("geoapify-key", SUBJECT,
                        "A Geoapify elutasította az API-kulcsot (HTTP " + status + "), ezért a címkereső nem működik.\n\n"
                                + "Teendő: nézd meg a GEOAPIFY_KEY értékét a Renderen (Environment), és hogy a kulcs "
                                + "megvan-e még itt: " + PLANS);
                throw new PlacesUnavailableException("down", "Address search could not answer just now");
            }
            if (status != 200) {
                log.warn("Geoapify answered {}", status);
                alerts.report("geoapify-error", SUBJECT,
                        "A Geoapify hibával válaszolt egy címkeresésre (HTTP " + status + ").\n\n"
                                + "Ha ez többször előfordul, nézd meg az állapotukat a " + PLANS + " oldalon.");
                throw new PlacesUnavailableException("down", "Address search could not answer just now");
            }
            body = json.readTree(response.body());
        } catch (IOException e) {
            alerts.report("geoapify-unreachable", SUBJECT,
                    "A Geoapify nem volt elérhető: " + e.getMessage() + "\n\n"
                            + "Ez általában rövid kiesés; ha órákig tart, nézd meg a " + PLANS + " oldalt.");
            throw new PlacesUnavailableException("down", "Address search could not be reached");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PlacesUnavailableException("down", "Address search was interrupted");
        }
        ObjectNode out = convert(body, settlementOnly);
        synchronized (cache) {
            cache.put(cacheKey, out);
        }
        return out;
    }

    /** Geoapify's results as GeoJSON features with the place's parts as properties. */
    static ObjectNode convert(JsonNode body, boolean settlementOnly) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        ObjectNode out = f.objectNode();
        ArrayNode features = out.putArray("features");
        for (JsonNode r : body.path("results")) {
            if (!r.has("lat") || !r.has("lon")) continue;
            String type = r.path("result_type").asText("");
            ObjectNode p = f.objectNode();
            if (!settlementOnly) {
                // A street's name is its street; a building's or a shop's name stays.
                if (!"street".equals(type) && !AREA_TYPES.contains(type)) put(p, "name", r, "name");
                put(p, "street", r, "street");
                put(p, "housenumber", r, "housenumber");
            }
            // The village or neighbourhood first, then the town (as the app shows them).
            String village = text(r, "village");
            if (village == null) village = text(r, "hamlet");
            if (village == null) village = text(r, "suburb");
            if (village != null) p.put("district", village);
            put(p, "city", r, "city");
            if (!p.has("city")) put(p, "city", r, "town");
            put(p, "county", r, "county");
            put(p, "state", r, "state");
            put(p, "country", r, "country");
            String code = text(r, "country_code");
            if (code != null) p.put("countrycode", code.toUpperCase(Locale.ROOT));
            // Areas and countries carry their box: [west, north, east, south].
            JsonNode b = r.path("bbox");
            if (b.has("lon1") && b.has("lat1") && b.has("lon2") && b.has("lat2")) {
                ArrayNode extent = p.putArray("extent");
                extent.add(Math.min(b.get("lon1").asDouble(), b.get("lon2").asDouble()));
                extent.add(Math.max(b.get("lat1").asDouble(), b.get("lat2").asDouble()));
                extent.add(Math.max(b.get("lon1").asDouble(), b.get("lon2").asDouble()));
                extent.add(Math.min(b.get("lat1").asDouble(), b.get("lat2").asDouble()));
            }
            p.put("osm_key", AREA_TYPES.contains(type) ? "place" : "building".equals(type) || "amenity".equals(type) ? "building" : "highway");
            if (r.has("distance")) p.put("distance", r.get("distance").asDouble());
            ObjectNode feature = features.addObject();
            feature.put("type", "Feature");
            ObjectNode geometry = feature.putObject("geometry");
            geometry.put("type", "Point");
            geometry.putArray("coordinates").add(r.get("lon").asDouble()).add(r.get("lat").asDouble());
            feature.set("properties", p);
        }
        return out;
    }

    private static void put(ObjectNode p, String to, JsonNode r, String from) {
        String v = text(r, from);
        if (v != null) p.put(to, v);
    }

    private static String text(JsonNode r, String field) {
        JsonNode v = r.get(field);
        return v == null || !v.isTextual() || v.asText().isBlank() ? null : v.asText().trim();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** [reason]: "busy" (the day's limit reached) or "down" (not set up, or failing). */
    public static class PlacesUnavailableException extends RuntimeException {
        private final String reason;

        public PlacesUnavailableException(String reason, String message) {
            super(message);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }
}
