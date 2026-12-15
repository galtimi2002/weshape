package com.weshape.backend.report.store;

import java.util.Optional;

/**
 * Where the made reports are kept (decided with Gál Timea, 2026-12-15): one PDF per assessment, made the
 * first time it is opened. Downloading gives the kept file; regenerating (PREMIUM2 only) replaces it.
 */
public interface ReportStore {

    /** The kept report, if there is one. */
    Optional<byte[]> get(String reportNumber);

    /** Keeps the report, replacing any kept before. */
    void put(String reportNumber, byte[] pdf);
}
