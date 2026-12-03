package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;

import java.util.List;
import java.util.UUID;

/** Port told about ingestion activity, for logging and metrics (ING-01, ADM-05). */
@FunctionalInterface
public interface IngestionObserver {

    IngestionObserver NONE = run -> { };

    void runFinished(IngestionRun run);

    /** The log entries for one source, just before they are stored. */
    default void entriesProduced(List<IngestionLogEntry> entries) {
    }

    /** Storing a source's log entries failed. Ingestion carries on regardless. */
    default void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) {
    }
}
