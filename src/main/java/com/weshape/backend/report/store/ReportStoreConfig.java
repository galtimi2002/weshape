package com.weshape.backend.report.store;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** R2 when its four settings are given (R2_ENDPOINT, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET); else memory. */
@Configuration
public class ReportStoreConfig {

    private static final Logger log = LoggerFactory.getLogger(ReportStoreConfig.class);

    @Bean
    ReportStore reportStore(@Value("${weshape.reports.r2.endpoint:}") String endpoint,
                            @Value("${weshape.reports.r2.access-key-id:}") String accessKeyId,
                            @Value("${weshape.reports.r2.secret-access-key:}") String secretAccessKey,
                            @Value("${weshape.reports.r2.bucket:}") String bucket) {
        if (endpoint.isBlank() || accessKeyId.isBlank() || secretAccessKey.isBlank() || bucket.isBlank()) {
            log.warn("R2 is not configured: reports are kept in memory and lost on restart");
            return new MemoryReportStore();
        }
        log.info("Reports are kept in the R2 bucket {}", bucket);
        return new R2ReportStore(endpoint, accessKeyId, secretAccessKey, bucket);
    }
}
