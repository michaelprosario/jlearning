package com.jlearning.core.catalog.domain;

import java.util.Objects;

/**
 * Where a source's content comes from. {@code value} is the normalized locator the admin registered
 * (a YouTube channel or playlist ID, or a feed URL) and must be unique. {@code resolvedFeedUrl} is
 * the URL that ingestion fetches.
 */
public record FeedLocator(String value, String resolvedFeedUrl) {

    public FeedLocator {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(resolvedFeedUrl, "resolvedFeedUrl");
    }
}
