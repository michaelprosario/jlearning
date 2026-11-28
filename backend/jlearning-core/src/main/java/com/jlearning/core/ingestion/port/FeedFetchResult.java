package com.jlearning.core.ingestion.port;

import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.HttpCacheHints;

import java.util.List;
import java.util.Objects;

/** The outcome of reading one source's feed. */
public sealed interface FeedFetchResult {

    /**
     * @param rejectedEntries one message per entry that could not be read; the rest are still imported
     * @param cacheHints      the feed's new {@code ETag} and {@code Last-Modified}, for the next run
     */
    record Fetched(List<FeedEntry> entries, List<String> rejectedEntries, HttpCacheHints cacheHints)
            implements FeedFetchResult {
        public Fetched {
            entries = List.copyOf(entries);
            rejectedEntries = rejectedEntries == null ? List.of() : List.copyOf(rejectedEntries);
        }
    }

    /** The feed answered HTTP 304, so nothing changed since the last run. */
    record NotModified(HttpCacheHints cacheHints) implements FeedFetchResult {
    }

    /** The feed could not be fetched or parsed. {@code error} is shown to admins. */
    record Failed(String error) implements FeedFetchResult {
        public Failed {
            Objects.requireNonNull(error, "error");
        }
    }
}
