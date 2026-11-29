package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;

import java.util.UUID;

/**
 * What a learner sees of a content source: no feed URLs, ingestion health or admin state.
 * {@code itemCount} is the number of items ingested from the source.
 */
public record LearnerSourceView(UUID id, String name, String description, SourceType sourceType, long itemCount) {

    static LearnerSourceView from(ContentSource s) {
        return new LearnerSourceView(s.getId(), s.getName(), s.getDescription(), s.getType(), s.getItemCount());
    }
}
