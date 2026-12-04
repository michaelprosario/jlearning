package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.domain.SourceRunResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * ADM-03 run detail: the run with its per-source counts and errors. {@code itemLogAvailable} is false
 * for a finished run with no ingestion log entries (expired, or from before ADM-05).
 */
public record IngestionRunView(UUID id, IngestionTrigger trigger, UUID triggeredBy, UUID scopeSourceId,
                               String scopeSourceName, RunStatus status, Instant startedAt, Instant finishedAt,
                               RunTotals totals, String failureReason, List<SourceRunResult> sourceResults,
                               boolean itemLogAvailable, EmbeddingRunResult embedding) {

    public static IngestionRunView from(IngestionRun run) {
        return from(run, true);
    }

    public static IngestionRunView from(IngestionRun run, boolean itemLogAvailable) {
        return new IngestionRunView(run.getId(), run.getTrigger(), run.getTriggeredBy(), run.getScopeSourceId(),
                run.getScopeSourceName(), run.getStatus(), run.getStartedAt(), run.getFinishedAt(),
                run.getTotals(), run.getFailureReason(), run.getSourceResults(), itemLogAvailable,
                run.getEmbedding());
    }
}
