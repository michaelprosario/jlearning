package com.jlearning.core.ingestion.port;

import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.HttpCacheHints;

import java.util.List;
import java.util.Objects;

/** The outcome of reading one source's feed. */
public sealed interface FeedFetchResult {

    /**
     * @param rejectedEntries one per entry that could not be read; the rest are still imported
     * @param cacheHints      the feed's new {@code ETag} and {@code Last-Modified}, for the next run
     */
    record Fetched(List<FeedEntry> entries, List<RejectedEntry> rejectedEntries, HttpCacheHints cacheHints)
            implements FeedFetchResult {
        public Fetched {
            entries = List.copyOf(entries);
            rejectedEntries = rejectedEntries == null ? List.of() : List.copyOf(rejectedEntries);
        }
    }

    /**
     * A feed entry that could not be read (ADM-05). {@code externalId} and {@code title} are whatever
     * the feed gave, when it gave them; {@code reason} completes "was skipped because …".
     */
    record RejectedEntry(String externalId, String title, String reason) {

        public RejectedEntry {
            externalId = blankToNull(externalId);
            title = blankToNull(title);
            reason = blankToNull(reason) == null ? "it could not be read" : reason.trim();
        }

        /** The sentence shown in run detail, e.g. {@code Entry "Ep 1" was skipped because it has no guid.} */
        public String message() {
            return (title == null ? "An entry" : "Entry \"" + title + "\"") + " was skipped because " + reason + ".";
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value.trim();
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
