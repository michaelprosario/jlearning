package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.SourceRunResult;

import java.util.List;
import java.util.Objects;

/** The outcome of ingesting one source: its counts for the run, and its ingestion log entries (ADM-05). */
public record SourceIngestion(SourceRunResult result, List<IngestionLogEntry> logEntries) {

    public SourceIngestion {
        Objects.requireNonNull(result, "result");
        logEntries = logEntries == null ? List.of() : List.copyOf(logEntries);
    }
}
