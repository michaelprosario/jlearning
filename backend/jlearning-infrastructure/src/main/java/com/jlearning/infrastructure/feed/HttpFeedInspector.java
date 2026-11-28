package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.port.FeedInspector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Fetches a feed once through {@link SafeHttpFetcher} and parses it with {@link RomeFeedParser}. */
@Component
public class HttpFeedInspector implements FeedInspector {

    private static final Logger log = LoggerFactory.getLogger(HttpFeedInspector.class);

    private final SafeHttpFetcher fetcher;
    private final RomeFeedParser parser;

    public HttpFeedInspector(SafeHttpFetcher fetcher, RomeFeedParser parser) {
        this.fetcher = fetcher;
        this.parser = parser;
    }

    @Override
    public FeedInspection inspect(String feedUrl) {
        try {
            SafeHttpFetcher.FetchResponse response = fetcher.get(feedUrl, Map.of());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return FeedInspection.unreachable("HTTP " + response.statusCode());
            }
            return parser.parse(response.body(), response.contentType());
        } catch (FeedFetchException e) {
            log.info("Feed inspection failed for {}: {}", feedUrl, e.getMessage());
            return FeedInspection.unreachable(e.getMessage());
        }
    }
}
