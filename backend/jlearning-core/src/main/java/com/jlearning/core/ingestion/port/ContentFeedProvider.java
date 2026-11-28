package com.jlearning.core.ingestion.port;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;

/**
 * Port that reads a source's feed and returns normalized entries (ING-02, ING-03). Infrastructure
 * has one per kind of feed (YouTube, RSS, Atom). Implementations send the source's cache hints as a
 * conditional request, retry network errors, and report failures as {@link FeedFetchResult.Failed}
 * rather than throwing.
 */
public interface ContentFeedProvider {

    boolean supports(SourceType type);

    FeedFetchResult fetch(ContentSource source);
}
