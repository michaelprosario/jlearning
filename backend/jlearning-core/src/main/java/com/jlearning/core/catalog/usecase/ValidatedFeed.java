package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.FeedInspector.FeedEntryPreview;

import java.util.List;

/**
 * A feed that was fetched and parsed as its type. {@code feedTitle} and {@code feedDescription}
 * can pre-fill the source name and description; {@code recentEntries} holds up to 5 newest entries.
 */
public record ValidatedFeed(SourceType sourceType, boolean typeDetected, FeedLocator feedLocator,
                            String feedTitle, String feedDescription, List<FeedEntryPreview> recentEntries) {

    public ValidatedFeed {
        recentEntries = List.copyOf(recentEntries);
    }
}
