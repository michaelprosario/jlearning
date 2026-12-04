package com.jlearning.infrastructure.persistence.ingestionrun;

import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@code ingestion_runs} collection (see domainEntities.md, section 3). {@code totals} is stored so
 * the run history can be listed without loading every source result (decision DM-6).
 */
@Document(collection = IngestionRunDocument.COLLECTION)
public class IngestionRunDocument {

    public static final String COLLECTION = "ingestion_runs";

    @Id
    private UUID id;
    private IngestionTrigger trigger;
    private UUID triggeredBy;
    private UUID scopeSourceId;
    private String scopeSourceName;
    private RunStatus status;
    private Instant startedAt;
    private Instant finishedAt;
    private TotalsDocument totals;
    private List<SourceResultDocument> sourceResults;
    private String failureReason;
    /** ING-05: the run's embedding phase; absent on runs from before it existed. */
    private EmbeddingDocument embedding;

    public static class EmbeddingDocument {
        private String model;
        private int checked;
        private int embedded;
        private int alreadyEmbedded;
        private int failed;
        private long durationMs;
        private EmbeddingSkipReason skippedReason;

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public int getChecked() { return checked; }
        public void setChecked(int checked) { this.checked = checked; }
        public int getEmbedded() { return embedded; }
        public void setEmbedded(int embedded) { this.embedded = embedded; }
        public int getAlreadyEmbedded() { return alreadyEmbedded; }
        public void setAlreadyEmbedded(int alreadyEmbedded) { this.alreadyEmbedded = alreadyEmbedded; }
        public int getFailed() { return failed; }
        public void setFailed(int failed) { this.failed = failed; }
        public long getDurationMs() { return durationMs; }
        public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
        public EmbeddingSkipReason getSkippedReason() { return skippedReason; }
        public void setSkippedReason(EmbeddingSkipReason skippedReason) { this.skippedReason = skippedReason; }
    }

    public static class TotalsDocument {
        private int sourcesProcessed;
        private int sourcesFailed;
        private int added;
        private int updated;
        private int skipped;
        private int failed;

        public int getSourcesProcessed() { return sourcesProcessed; }
        public void setSourcesProcessed(int sourcesProcessed) { this.sourcesProcessed = sourcesProcessed; }
        public int getSourcesFailed() { return sourcesFailed; }
        public void setSourcesFailed(int sourcesFailed) { this.sourcesFailed = sourcesFailed; }
        public int getAdded() { return added; }
        public void setAdded(int added) { this.added = added; }
        public int getUpdated() { return updated; }
        public void setUpdated(int updated) { this.updated = updated; }
        public int getSkipped() { return skipped; }
        public void setSkipped(int skipped) { this.skipped = skipped; }
        public int getFailed() { return failed; }
        public void setFailed(int failed) { this.failed = failed; }
    }

    public static class SourceResultDocument {
        private UUID sourceId;
        private String sourceName;
        private SourceRunStatus status;
        private int added;
        private int updated;
        private int skipped;
        private int failed;
        private List<String> errors;
        private long durationMs;

        public UUID getSourceId() { return sourceId; }
        public void setSourceId(UUID sourceId) { this.sourceId = sourceId; }
        public String getSourceName() { return sourceName; }
        public void setSourceName(String sourceName) { this.sourceName = sourceName; }
        public SourceRunStatus getStatus() { return status; }
        public void setStatus(SourceRunStatus status) { this.status = status; }
        public int getAdded() { return added; }
        public void setAdded(int added) { this.added = added; }
        public int getUpdated() { return updated; }
        public void setUpdated(int updated) { this.updated = updated; }
        public int getSkipped() { return skipped; }
        public void setSkipped(int skipped) { this.skipped = skipped; }
        public int getFailed() { return failed; }
        public void setFailed(int failed) { this.failed = failed; }
        public List<String> getErrors() { return errors; }
        public void setErrors(List<String> errors) { this.errors = errors; }
        public long getDurationMs() { return durationMs; }
        public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public IngestionTrigger getTrigger() { return trigger; }
    public void setTrigger(IngestionTrigger trigger) { this.trigger = trigger; }
    public UUID getTriggeredBy() { return triggeredBy; }
    public void setTriggeredBy(UUID triggeredBy) { this.triggeredBy = triggeredBy; }
    public UUID getScopeSourceId() { return scopeSourceId; }
    public void setScopeSourceId(UUID scopeSourceId) { this.scopeSourceId = scopeSourceId; }
    public String getScopeSourceName() { return scopeSourceName; }
    public void setScopeSourceName(String scopeSourceName) { this.scopeSourceName = scopeSourceName; }
    public RunStatus getStatus() { return status; }
    public void setStatus(RunStatus status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public TotalsDocument getTotals() { return totals; }
    public void setTotals(TotalsDocument totals) { this.totals = totals; }
    public List<SourceResultDocument> getSourceResults() { return sourceResults; }
    public void setSourceResults(List<SourceResultDocument> sourceResults) { this.sourceResults = sourceResults; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public EmbeddingDocument getEmbedding() { return embedding; }
    public void setEmbedding(EmbeddingDocument embedding) { this.embedding = embedding; }
}
