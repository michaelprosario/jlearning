package com.jlearning.core.learning.port;

import com.jlearning.core.catalog.domain.ContentItem;

import java.util.Objects;

/**
 * A content item as the learner catalog returns it, with its source's name. List queries may leave
 * the item's long description out.
 */
public record ListedPodcast(ContentItem item, String sourceName) {

    public ListedPodcast {
        Objects.requireNonNull(item, "item");
    }
}
