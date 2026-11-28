package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.IngestionHealth;
import com.jlearning.core.catalog.domain.LastResult;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;

import java.time.Instant;
import java.util.UUID;

/** Admin read model of a content source (ADM-01 list and detail). */
public record ContentSourceView(UUID id, String name, String description, SourceType sourceType,
                                String feedLocator, String resolvedFeedUrl, SourceStatus status,
                                boolean ingestionEnabled, boolean unhealthy, Instant lastIngestionAt,
                                LastResult lastIngestionResult, String lastIngestionError,
                                int consecutiveFailures, long itemCount, Instant createdAt, Instant updatedAt) {

    public static ContentSourceView from(ContentSource s) {
        IngestionHealth h = s.getHealth();
        return new ContentSourceView(s.getId(), s.getName(), s.getDescription(), s.getType(),
                s.getFeedLocator().value(), s.getFeedLocator().resolvedFeedUrl(), s.getStatus(),
                s.isIngestionEnabled(), h.isUnhealthy(), h.lastRunAt(), h.lastResult(), h.lastError(),
                h.consecutiveFailures(), s.getItemCount(), s.getCreatedAt(), s.getUpdatedAt());
    }
}
