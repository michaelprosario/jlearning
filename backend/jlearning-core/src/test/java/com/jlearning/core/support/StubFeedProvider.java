package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.port.ContentFeedProvider;
import com.jlearning.core.ingestion.port.FeedFetchResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Returns a canned result per source; sources without one fail. Records every fetch. */
public class StubFeedProvider implements ContentFeedProvider {

    private final Map<UUID, FeedFetchResult> results = new HashMap<>();
    private final Map<UUID, RuntimeException> crashes = new HashMap<>();
    public final List<ContentSource> fetched = new ArrayList<>();

    public StubFeedProvider respond(ContentSource source, FeedFetchResult result) {
        results.put(source.getId(), result);
        return this;
    }

    public StubFeedProvider crash(ContentSource source, RuntimeException error) {
        crashes.put(source.getId(), error);
        return this;
    }

    @Override
    public boolean supports(SourceType type) {
        return true;
    }

    @Override
    public FeedFetchResult fetch(ContentSource source) {
        fetched.add(source);
        if (crashes.containsKey(source.getId())) {
            throw crashes.get(source.getId());
        }
        return results.getOrDefault(source.getId(), new FeedFetchResult.Failed("HTTP 404"));
    }
}
