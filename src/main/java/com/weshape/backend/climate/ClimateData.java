package com.weshape.backend.climate;

import com.weshape.backend.wind.RangeSource;
import com.weshape.backend.wind.RangeSources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The monthly temperatures, built by the "Build climate data" workflow (tool/climate_build.py) into
 * the same R2 bucket as the map data, under climate/. Read once (about 10 MB) and kept in memory;
 * if it cannot be read, tried again after a few minutes.
 */
@Component
public class ClimateData {

    private static final Logger log = LoggerFactory.getLogger(ClimateData.class);

    public static final String SOURCE = "ERA5 monthly averaged reanalysis, 2016–2025 (Copernicus C3S, CC-BY 4.0)";
    static final String KEY = "t2m-monthly.bin.gz";
    private static final long RETRY_AFTER_MS = 5 * 60 * 1000;

    private final RangeSource source;
    private final String prefix;
    private volatile ClimateGrid grid;
    private volatile long failedAt;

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

    private ClimateGrid grid() {
        ClimateGrid g = grid;
        if (g != null || source == null) return g;
        synchronized (this) {
            if (grid != null) return grid;
            if (System.currentTimeMillis() - failedAt < RETRY_AFTER_MS) return null;
            try {
                grid = ClimateGrid.read(source.readAll(prefix + KEY));
                log.info("Climate data read from {}", source.describe());
            } catch (Exception e) {
                failedAt = System.currentTimeMillis();
                log.warn("Climate data unreadable from {}: {}", source.describe(), e.getMessage());
            }
            return grid;
        }
    }
}
