package com.weshape.backend.report.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps the reports in memory: for tests and a local run without R2 keys. Lost when the backend restarts. */
public class MemoryReportStore implements ReportStore {

    private final Map<String, byte[]> reports = new ConcurrentHashMap<>();

    @Override
    public Optional<byte[]> get(String reportNumber) {
        return Optional.ofNullable(reports.get(reportNumber));
    }

    @Override
    public void put(String reportNumber, byte[] pdf) {
        reports.put(reportNumber, pdf);
    }
}
