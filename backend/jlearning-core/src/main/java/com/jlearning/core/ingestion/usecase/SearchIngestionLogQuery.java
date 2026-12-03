package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * ADM-05: one page of the ingestion log, newest first. Every filter is optional; {@code from} is
 * inclusive and {@code to} exclusive.
 */
public record SearchIngestionLogQuery(UUID runId, UUID sourceId, Set<IngestionLogOutcome> outcomes,
                                      IngestionTrigger trigger, RunScope runScope, Instant from, Instant to,
                                      Integer page, Integer pageSize) {

    public static SearchIngestionLogQuery forRun(UUID runId) {
        return new SearchIngestionLogQuery(runId, null, null, null, null, null, null, null, null);
    }
}
