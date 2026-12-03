package com.weshape.backend.climate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.wind.RangeSource;
import com.weshape.backend.wind.RangeSources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The monthly temperatures, built by the "Build climate data" workflow (tool/climate_build.py) into
 * the same R2 bucket as the map data, under climate/. Read (about 10 MB) and kept in memory; if it cannot be read,
 * tried again after a few minutes. Every {@value #REFRESH_HOURS} hours it looks at t2m-monthly.json and reads the
 * table again when it was rebuilt (the workflow moves the 10 years on once a year by itself; Gál Timea,
 * 2026-12-03), so no restart is needed; the report then names the new years ({@link #source()}).
 */
@Component
public class ClimateData {

    private static final Logger log = LoggerFactory.getLogger(ClimateData.class);

    public static final String SOURCE = "ERA5 monthly averaged reanalysis, 2016–2025 (Copernicus C3S, CC-BY 4.0)";
    static final String KEY = "t2m-monthly.bin.gz";
    static final String INFO = "t2m-monthly.json";
    static final int REFRESH_HOURS = 6;
    private static final long REFRESH_MS = REFRESH_HOURS * 60 * 60 * 1000L;
    private static final long RETRY_AFTER_MS = 5 * 60 * 1000;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** The source line of the table last read, with its years (one climate table per backend). */
    private static volatile String label = SOURCE;

    private final RangeSource source;
    private final String prefix;
    private volatile ClimateGrid grid;
    /** The "built" stamp of the table read, from t2m-monthly.json (null when that file was not there). */
    private volatile String built;
    private volatile long failedAt;
    private volatile long checkedAt;

    @Autowired
    public ClimateData(
            @Value("${weshape.wind.r2.account-id:}") String accountId,
            @Value("${weshape.wind.r2.bucket:}") String bucket,
            @Value("${weshape.wind.r2.access-key-id:}") String accessKey,
            @Value("${weshape.wind.r2.secret-access-key:}") String secretKey,
            @Value("${weshape.wind.local-dir:}") String localDir,
            @Value("${weshape.climate.prefix:climate/}") String prefix) {
        this(RangeSources.configured(accountId, bucket, accessKey, secretKey, localDir), prefix);
        if (source != null) Thread.ofVirtual().name("climate-warm-up").start(this::grid);
    }

    /** For tests and other callers that bring their own source. */
    public ClimateData(RangeSource source, String prefix) {
        this.source = source;
        this.prefix = prefix;
    }

    /** The average temperature of each month at the place (°C, January first); null when not known. */
    public double[] monthlyMeanC(double lat, double lon) {
        ClimateGrid g = grid();
        return g == null ? null : g.monthlyMeanC(lat, lon);
    }

    /** The source line of the climate data, with the years it averages. */
    public static String source() {
        return label;
    }

    /** Looks for a rebuilt table at the next lookup (for tests). */
    void refreshNow() {
        checkedAt = 0;
    }

    private ClimateGrid grid() {
        ClimateGrid g = grid;
        long now = System.currentTimeMillis();
        if (source == null || g != null && now - checkedAt < REFRESH_MS) return g;
        synchronized (this) {
            g = grid;
            if (g != null && now - checkedAt < REFRESH_MS) return g;
            if (g == null && now - failedAt < RETRY_AFTER_MS) return null;
            checkedAt = now;
            JsonNode info = null;
            try {
                info = MAPPER.readTree(source.readAll(prefix + INFO));
            } catch (Exception e) {
                // no description: the table is read once, as before
            }
            String stamp = info == null ? null : info.path("built").asText(null);
            if (g != null && (stamp == null || stamp.equals(built))) return g;
            try {
                grid = ClimateGrid.read(source.readAll(prefix + KEY));
                built = stamp;
                JsonNode years = info == null ? null : info.path("years");
                if (years != null && years.size() == 2) {
                    label = "ERA5 monthly averaged reanalysis, " + years.get(0).asInt() + "–" + years.get(1).asInt()
                            + " (Copernicus C3S, CC-BY 4.0)";
                }
                log.info("Climate data read from {}{}", source.describe(), stamp == null ? "" : " (built " + stamp + ")");
            } catch (Exception e) {
                if (g == null) {
                    failedAt = now;
                } else {
                    checkedAt = now - REFRESH_MS + RETRY_AFTER_MS; // keep the old table, try again soon
                }
                log.warn("Climate data unreadable from {}: {}", source.describe(), e.getMessage());
            }
            return grid;
        }
    }
}
