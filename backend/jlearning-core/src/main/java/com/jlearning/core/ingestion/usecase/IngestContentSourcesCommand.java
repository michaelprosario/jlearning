package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionTrigger;

import java.util.UUID;

/**
 * ING-01: run ingestion now, on the caller's thread, and return when it finishes. Used by the daily
 * schedule. {@code sourceId} null means every active, ingestion-enabled source.
 */
public record IngestContentSourcesCommand(IngestionTrigger trigger, UUID sourceId, UUID triggeredBy) {

    public static IngestContentSourcesCommand scheduled() {
        return new IngestContentSourcesCommand(IngestionTrigger.SCHEDULED, null, null);
    }
}
