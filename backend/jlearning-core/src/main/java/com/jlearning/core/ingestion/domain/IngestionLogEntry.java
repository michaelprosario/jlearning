package com.jlearning.core.ingestion.domain;

import com.jlearning.core.catalog.domain.ContentSource;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One row of the ingestion log (ADM-05): a content item that ingestion added, updated or failed to
 * ingest, or a source whose feed could not be read. Written once, never updated. Run and source
 * details are copied in so the log reads correctly after a source is renamed or deleted.
 *
 * @param contentItemId null for {@code SOURCE_FAILED}, and for {@code ITEM_FAILED} when no item exists yet
 * @param externalId    null for {@code SOURCE_FAILED}, or when the feed entry had none
 * @param itemTitle     null for {@code SOURCE_FAILED}; may be null for an unreadable entry
 * @param failureStage  set only for failures
 * @param reason        set only for failures; one line, at most {@value SourceRunResult#MAX_ERROR_LENGTH} characters
 */
public record IngestionLogEntry(UUID id, UUID runId, IngestionTrigger trigger, RunScope runScope, UUID sourceId,
                                String sourceName, UUID contentItemId, String externalId, String itemTitle,
                                IngestionLogOutcome outcome, FailureStage failureStage, String reason,
                                Instant occurredAt) {

    public IngestionLogEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(trigger, "trigger");
        Objects.requireNonNull(runScope, "runScope");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(occurredAt, "occurredAt");
        itemTitle = SourceRunResult.shorten(itemTitle);
        reason = SourceRunResult.shorten(reason);
        switch (outcome) {
            case ADDED, UPDATED -> {
                require(contentItemId != null, "contentItemId is required for " + outcome);
                require(externalId != null, "externalId is required for " + outcome);
                require(failureStage == null && reason == null, "a success has no failure stage or reason");
            }
            case ITEM_FAILED -> {
                require(FailureStage.ITEM_STAGES.contains(failureStage), "invalid stage for an item failure");
                require(reason != null, "reason is required for a failure");
            }
            case SOURCE_FAILED -> {
                require(FailureStage.SOURCE_STAGES.contains(failureStage), "invalid stage for a source failure");
                require(reason != null, "reason is required for a failure");
                require(contentItemId == null && externalId == null && itemTitle == null,
                        "a source failure has no item");
            }
        }
    }

    public static IngestionLogEntry added(UUID id, RunContext run, ContentSource source, UUID itemId,
                                          String externalId, String title, Instant at) {
        return of(id, run, source, itemId, externalId, title, IngestionLogOutcome.ADDED, null, null, at);
    }

    public static IngestionLogEntry updated(UUID id, RunContext run, ContentSource source, UUID itemId,
                                            String externalId, String title, Instant at) {
        return of(id, run, source, itemId, externalId, title, IngestionLogOutcome.UPDATED, null, null, at);
    }

    public static IngestionLogEntry itemFailed(UUID id, RunContext run, ContentSource source, UUID itemId,
                                               String externalId, String title, FailureStage stage, String reason,
                                               Instant at) {
        return of(id, run, source, itemId, externalId, title, IngestionLogOutcome.ITEM_FAILED, stage,
                reason == null ? "Unknown error" : reason, at);
    }

    /** An item failure outside a source's own ingestion, e.g. embedding (ING-05), where only the source's ID and name are at hand. */
    public static IngestionLogEntry itemFailed(UUID id, RunContext run, UUID sourceId, String sourceName, UUID itemId,
                                               String externalId, String title, FailureStage stage, String reason,
                                               Instant at) {
        return new IngestionLogEntry(id, run.runId(), run.trigger(), run.runScope(), sourceId, sourceName, itemId,
                externalId, title, IngestionLogOutcome.ITEM_FAILED, stage, reason == null ? "Unknown error" : reason,
                at);
    }

    public static IngestionLogEntry sourceFailed(UUID id, RunContext run, ContentSource source, FailureStage stage,
                                                 String reason, Instant at) {
        return of(id, run, source, null, null, null, IngestionLogOutcome.SOURCE_FAILED, stage,
                reason == null ? "Unknown error" : reason, at);
    }

    public boolean isFailure() {
        return outcome == IngestionLogOutcome.ITEM_FAILED || outcome == IngestionLogOutcome.SOURCE_FAILED;
    }

    private static IngestionLogEntry of(UUID id, RunContext run, ContentSource source, UUID itemId, String externalId,
                                        String title, IngestionLogOutcome outcome, FailureStage stage, String reason,
                                        Instant at) {
        return new IngestionLogEntry(id, run.runId(), run.trigger(), run.runScope(), source.getId(), source.getName(),
                itemId, externalId, title, outcome, stage, reason, at);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
