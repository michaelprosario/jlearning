package com.jlearning.infrastructure.feed;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Limits for outbound feed fetches (ING-03 SSRF protection).
 *
 * @param allowPrivateNetworks only for local development against a feed on localhost; keep false elsewhere
 */
@ConfigurationProperties(prefix = "jlearning.feed.fetch")
public record FeedFetchProperties(Duration connectTimeout, Duration requestTimeout, Long maxBytes,
                                  Integer maxRedirects, String userAgent, boolean allowPrivateNetworks) {

    public FeedFetchProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(10) : connectTimeout;
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(30) : requestTimeout;
        maxBytes = maxBytes == null ? 10L * 1024 * 1024 : maxBytes;
        maxRedirects = maxRedirects == null ? 5 : maxRedirects;
        userAgent = userAgent == null || userAgent.isBlank() ? "jLearningFeedFetcher/0.1" : userAgent;
    }

    public static FeedFetchProperties defaults() {
        return new FeedFetchProperties(null, null, null, null, null, false);
    }
}
