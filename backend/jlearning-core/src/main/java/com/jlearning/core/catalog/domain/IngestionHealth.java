package com.jlearning.core.catalog.domain;

import java.time.Instant;

/** How ingestion has gone for a source. Three failures in a row make it unhealthy (ADM-03). */
public record IngestionHealth(Instant lastRunAt, Instant lastSuccessAt, LastResult lastResult,
                              String lastError, int consecutiveFailures) {

    public static final int UNHEALTHY_AFTER_FAILURES = 3;

    public static IngestionHealth neverRun() {
        return new IngestionHealth(null, null, null, null, 0);
    }

    public boolean isUnhealthy() {
        return consecutiveFailures >= UNHEALTHY_AFTER_FAILURES;
    }

    public IngestionHealth recordSuccess(Instant at, LastResult result) {
        return new IngestionHealth(at, at, result, null, 0);
    }

    public IngestionHealth recordFailure(Instant at, String error) {
        return new IngestionHealth(at, lastSuccessAt, LastResult.FAILED, error, consecutiveFailures + 1);
    }
}
