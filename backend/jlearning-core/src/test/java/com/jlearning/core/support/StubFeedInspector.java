package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.port.FeedInspector;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Returns canned inspections per URL; unknown URLs are unreachable. Records every fetch. */
public class StubFeedInspector implements FeedInspector {

    private final Map<String, FeedInspection> responses = new HashMap<>();
    public final List<String> fetched = new ArrayList<>();

    public StubFeedInspector respond(String url, FeedInspection inspection) {
        responses.put(url, inspection);
        return this;
    }

    public StubFeedInspector feed(String url, FeedFormat format, String title) {
        return respond(url, new FeedInspection(null, format, null, title, title + " description",
                List.of(new FeedEntryPreview("Episode 1", Instant.parse("2026-11-01T00:00:00Z"), url + "#1"))));
    }

    @Override
    public FeedInspection inspect(String feedUrl) {
        fetched.add(feedUrl);
        return responses.getOrDefault(feedUrl, FeedInspection.unreachable("HTTP 404"));
    }
}
