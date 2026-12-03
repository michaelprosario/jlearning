package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;

import java.time.Instant;
import java.util.UUID;

/** One row of the ingestion log table (ADM-05). */
public record IngestionLogEntryView(UUID id, UUID runId, IngestionTrigger trigger, RunScope runScope, UUID sourceId,
                                    String sourceName, UUID contentItemId, String externalId, String itemTitle,
                                    IngestionLogOutcome outcome, FailureStage failureStage, String reason,
                                    Instant occurredAt) {

    public static IngestionLogEntryView from(IngestionLogEntry e) {
        return new IngestionLogEntryView(e.id(), e.runId(), e.trigger(), e.runScope(), e.sourceId(), e.sourceName(),
                e.contentItemId(), e.externalId(), e.itemTitle(), e.outcome(), e.failureStage(), e.reason(),
                e.occurredAt());
    }
}
