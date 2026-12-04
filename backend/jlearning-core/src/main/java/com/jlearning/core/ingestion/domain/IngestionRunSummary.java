package com.jlearning.core.ingestion.domain;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;

import java.time.Instant;
import java.util.UUID;

/** A run without its per-source results: one row of the run history (ADM-03). */
public record IngestionRunSummary(UUID id, IngestionTrigger trigger, UUID triggeredBy, UUID scopeSourceId,
                                  String scopeSourceName, RunStatus status, Instant startedAt, Instant finishedAt,
                                  RunTotals totals, String failureReason,
                                  EmbeddingRunResult embedding) {
}
