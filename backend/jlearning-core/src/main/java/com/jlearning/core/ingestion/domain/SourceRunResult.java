package com.jlearning.core.ingestion.domain;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Per-source counts for one run (ADM-03 run detail). {@code failed} counts entries that could not be
 * read or saved; {@code errors} explains them, or explains why the whole source failed.
 */
public record SourceRunResult(UUID sourceId, String sourceName, SourceRunStatus status, int added, int updated,
                              int skipped, int failed, List<String> errors, long durationMs) {

    public static final int MAX_ERRORS = 10;
    public static final int MAX_ERROR_LENGTH = 500;

    public SourceRunResult {
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(status, "status");
        errors = errors == null ? List.of() : errors.stream()
                .filter(Objects::nonNull)
                .map(SourceRunResult::shorten)
                .filter(Objects::nonNull)
                .limit(MAX_ERRORS)
                .toList();
        durationMs = Math.max(0, durationMs);
    }

    public static SourceRunResult failed(UUID sourceId, String sourceName, String error, long durationMs) {
        return new SourceRunResult(sourceId, sourceName, SourceRunStatus.FAILED, 0, 0, 0, 0,
                List.of(error == null ? "Unknown error" : error), durationMs);
    }

    public static SourceRunResult notModified(UUID sourceId, String sourceName, long durationMs) {
        return new SourceRunResult(sourceId, sourceName, SourceRunStatus.NOT_MODIFIED, 0, 0, 0, 0, List.of(),
                durationMs);
    }

    /** One line, at most {@value #MAX_ERROR_LENGTH} characters; null or blank becomes null. */
    static String shorten(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String oneLine = message.replaceAll("\\s+", " ").trim();
        return oneLine.length() > MAX_ERROR_LENGTH ? oneLine.substring(0, MAX_ERROR_LENGTH - 1) + "…" : oneLine;
    }
}
