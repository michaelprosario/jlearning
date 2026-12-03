package com.jlearning.infrastructure.persistence.ingestionlog;

import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/** {@code ingestion_log_entries} collection (ADM-05). Append-only; expired by a TTL index on {@code occurredAt}. */
@Document(collection = IngestionLogEntryDocument.COLLECTION)
public class IngestionLogEntryDocument {

    public static final String COLLECTION = "ingestion_log_entries";

    @Id
    private UUID id;
    private UUID runId;
    private IngestionTrigger trigger;
    private RunScope runScope;
    private UUID sourceId;
    private String sourceName;
    private UUID contentItemId;
    private String externalId;
    private String itemTitle;
    private IngestionLogOutcome outcome;
    private FailureStage failureStage;
    private String reason;
    private Instant occurredAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRunId() { return runId; }
    public void setRunId(UUID runId) { this.runId = runId; }
    public IngestionTrigger getTrigger() { return trigger; }
    public void setTrigger(IngestionTrigger trigger) { this.trigger = trigger; }
    public RunScope getRunScope() { return runScope; }
    public void setRunScope(RunScope runScope) { this.runScope = runScope; }
    public UUID getSourceId() { return sourceId; }
    public void setSourceId(UUID sourceId) { this.sourceId = sourceId; }
    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }
    public UUID getContentItemId() { return contentItemId; }
    public void setContentItemId(UUID contentItemId) { this.contentItemId = contentItemId; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getItemTitle() { return itemTitle; }
    public void setItemTitle(String itemTitle) { this.itemTitle = itemTitle; }
    public IngestionLogOutcome getOutcome() { return outcome; }
    public void setOutcome(IngestionLogOutcome outcome) { this.outcome = outcome; }
    public FailureStage getFailureStage() { return failureStage; }
    public void setFailureStage(FailureStage failureStage) { this.failureStage = failureStage; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
