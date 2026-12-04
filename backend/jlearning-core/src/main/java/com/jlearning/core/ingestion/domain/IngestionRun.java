package com.jlearning.core.ingestion.domain;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.shared.Entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One run of the ingestion process (ING-01, ADM-03). Created {@code RUNNING}, gains one result per
 * source, then completes with a status worked out from those results.
 */
public class IngestionRun extends Entity {

    public static final String INTERRUPTED =
            "The run was interrupted before it finished (the application stopped or lost its lock).";

    private final IngestionTrigger trigger;
    private final UUID triggeredBy;
    private final UUID scopeSourceId;
    private final String scopeSourceName;
    private RunStatus status;
    private final Instant startedAt;
    private Instant finishedAt;
    private final List<SourceRunResult> sourceResults;
    private String failureReason;
    private EmbeddingRunResult embedding;

    /** Rebuilds a run from stored state. Use {@link #start} for a new one. */
    public IngestionRun(UUID id, IngestionTrigger trigger, UUID triggeredBy, UUID scopeSourceId,
                        String scopeSourceName, RunStatus status, Instant startedAt, Instant finishedAt,
                        List<SourceRunResult> sourceResults, String failureReason, EmbeddingRunResult embedding) {
        super(id);
        this.trigger = Objects.requireNonNull(trigger, "trigger");
        this.triggeredBy = triggeredBy;
        this.scopeSourceId = scopeSourceId;
        this.scopeSourceName = scopeSourceName;
        this.status = status == null ? RunStatus.RUNNING : status;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.finishedAt = finishedAt;
        this.sourceResults = sourceResults == null ? new ArrayList<>() : new ArrayList<>(sourceResults);
        this.failureReason = failureReason;
        this.embedding = embedding;
    }

    /**
     * @param triggeredBy   the admin who asked for the run; null when scheduled or automatic
     * @param scopeSourceId the only source to ingest; null means every ingestible source
     */
    public static IngestionRun start(UUID id, IngestionTrigger trigger, UUID triggeredBy, UUID scopeSourceId,
                                     String scopeSourceName, Instant now) {
        return new IngestionRun(id, trigger, triggeredBy, scopeSourceId, scopeSourceName, RunStatus.RUNNING,
                now, null, List.of(), null, null);
    }

    public void addSourceResult(SourceRunResult result) {
        requireRunning();
        sourceResults.add(Objects.requireNonNull(result, "result"));
    }

    /**
     * ING-05: what the run's embedding phase did. It never changes the run's status: an item that
     * can't be embedded is still saved and shown, and is retried next run.
     */
    public void recordEmbedding(EmbeddingRunResult result) {
        requireRunning();
        embedding = Objects.requireNonNull(result, "result");
    }

    /**
     * {@code SUCCEEDED} when every source succeeded or was not modified (including a run with no
     * sources), {@code FAILED} when every source failed, {@code PARTIALLY_FAILED} otherwise.
     */
    public void complete(Instant now) {
        requireRunning();
        long failures = sourceResults.stream().filter(r -> r.status() == SourceRunStatus.FAILED).count();
        if (failures == 0) {
            status = RunStatus.SUCCEEDED;
        } else if (failures == sourceResults.size()) {
            status = RunStatus.FAILED;
        } else {
            status = RunStatus.PARTIALLY_FAILED;
        }
        finishedAt = now;
    }

    /** Ends the run as {@code FAILED} without processing the remaining sources. Results so far are kept. */
    public void abort(String reason, Instant now) {
        if (status != RunStatus.RUNNING) {
            return;
        }
        status = RunStatus.FAILED;
        failureReason = reason;
        finishedAt = now;
    }

    public boolean isRunning() {
        return status == RunStatus.RUNNING;
    }

    public RunTotals getTotals() {
        return RunTotals.of(sourceResults);
    }

    public IngestionRunSummary summary() {
        return new IngestionRunSummary(getId(), trigger, triggeredBy, scopeSourceId, scopeSourceName, status,
                startedAt, finishedAt, getTotals(), failureReason, embedding);
    }

    private void requireRunning() {
        if (status != RunStatus.RUNNING) {
            throw new IllegalStateException("Run " + getId() + " has already finished");
        }
    }

    public IngestionTrigger getTrigger() {
        return trigger;
    }

    public UUID getTriggeredBy() {
        return triggeredBy;
    }

    public UUID getScopeSourceId() {
        return scopeSourceId;
    }

    public String getScopeSourceName() {
        return scopeSourceName;
    }

    public RunStatus getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public List<SourceRunResult> getSourceResults() {
        return List.copyOf(sourceResults);
    }

    public String getFailureReason() {
        return failureReason;
    }

    /** Null until the embedding phase has run, and for runs from before ING-05. */
    public EmbeddingRunResult getEmbedding() {
        return embedding;
    }
}
