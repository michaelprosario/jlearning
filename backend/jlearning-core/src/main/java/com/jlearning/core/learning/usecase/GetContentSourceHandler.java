package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;

import java.util.Optional;

/**
 * As a learner, I can explore a content source. A source that doesn't exist or is inactive is
 * "not found", so learners can't tell those cases apart.
 */
public class GetContentSourceHandler {

    static final String NOT_FOUND = "Content source not found.";

    private final ContentSourceRepository sources;

    public GetContentSourceHandler(ContentSourceRepository sources) {
        this.sources = sources;
    }

    public Result<LearnerSourceView> handle(GetContentSourceQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        if (query.sourceId() == null) {
            return Result.invalid("sourceId", "Source ID is required.");
        }
        Optional<ContentSource> found = sources.findById(query.sourceId()).filter(ContentSource::isActive);
        return found.map(s -> Result.ok(LearnerSourceView.from(s))).orElseGet(() -> Result.notFound(NOT_FOUND));
    }
}
