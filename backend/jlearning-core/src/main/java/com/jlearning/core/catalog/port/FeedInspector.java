package com.jlearning.core.catalog.port;

import com.jlearning.core.catalog.domain.FeedFormat;

import java.time.Instant;
import java.util.List;

/**
 * Port that fetches a feed URL once and reports what it contains (ADM-01 "validate feed").
 * Implementations must guard against SSRF and cap response size.
 */
public interface FeedInspector {

    FeedInspection inspect(String feedUrl);

    /**
     * {@code fetchError} is set when the URL could not be fetched at all (network error, HTTP error,
     * blocked address). Otherwise {@code format} says what came back, and {@code parseError} explains
     * an {@link FeedFormat#UNKNOWN} result.
     */
    record FeedInspection(String fetchError, FeedFormat format, String parseError, String title,
                          String description, List<FeedEntryPreview> entries) {

        public FeedInspection {
            entries = entries == null ? List.of() : List.copyOf(entries);
        }

        public static FeedInspection unreachable(String error) {
            return new FeedInspection(error, null, null, null, null, List.of());
        }

        public boolean reachable() {
            return fetchError == null;
        }
    }

    record FeedEntryPreview(String title, Instant publishedAt, String link) {
    }
}
