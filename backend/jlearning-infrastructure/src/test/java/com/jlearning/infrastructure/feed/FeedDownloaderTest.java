package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ING-01 retries and per-source time budget; ING-03 conditional requests. */
class FeedDownloaderTest {

    private static final String URL = "https://example.com/feed.xml";

    private SafeHttpFetcher fetcher;
    private Instant now;
    private final List<Duration> sleeps = new ArrayList<>();

    @BeforeEach
    void setUp() {
        fetcher = mock(SafeHttpFetcher.class);
        now = Instant.parse("2026-11-27T02:00:00Z");
    }

    private FeedDownloader downloader(Duration budget) {
        IngestionProperties props = new IngestionProperties(null, null, null, budget, 3, Duration.ofSeconds(2), null, null);
        Clock clock = () -> now;
        return new FeedDownloader(fetcher, props, clock, d -> {
            sleeps.add(d);
            now = now.plus(d);
        });
    }

    private static SafeHttpFetcher.FetchResponse response(int status, Map<String, List<String>> headers) {
        return new SafeHttpFetcher.FetchResponse(status, "application/rss+xml", "<rss/>".getBytes(), URI.create(URL),
                headers);
    }

    @Test
    void sendsTheLastRunsValidatorsAndReportsNotModified() throws Exception {
        when(fetcher.get(eq(URL), anyMap())).thenReturn(response(304, Map.of()));

        FeedDownloader.Download result = downloader(Duration.ofSeconds(60))
                .download(URL, new HttpCacheHints("\"abc\"", "Fri, 20 Nov 2026 10:00:00 GMT"));

        verify(fetcher).get(URL, Map.of("If-None-Match", "\"abc\"", "If-Modified-Since", "Fri, 20 Nov 2026 10:00:00 GMT"));
        assertThat(result).isEqualTo(new FeedDownloader.NotModified(
                new HttpCacheHints("\"abc\"", "Fri, 20 Nov 2026 10:00:00 GMT")));
    }

    @Test
    void returnsTheBodyAndTheNewValidators() throws Exception {
        when(fetcher.get(eq(URL), anyMap())).thenReturn(response(200, Map.of("etag", List.of("\"v2\""))));

        FeedDownloader.Body body = (FeedDownloader.Body) downloader(Duration.ofSeconds(60)).download(URL, null);

        verify(fetcher).get(URL, Map.of());
        assertThat(body.cacheHints()).isEqualTo(new HttpCacheHints("\"v2\"", null));
        assertThat(new String(body.bytes())).isEqualTo("<rss/>");
    }

    @Test
    void retriesServerErrorsWithExponentialBackoff() throws Exception {
        when(fetcher.get(eq(URL), anyMap()))
                .thenReturn(response(503, Map.of()))
                .thenThrow(new FeedFetchException("Timed out fetching example.com", null, true))
                .thenReturn(response(200, Map.of()));

        assertThat(downloader(Duration.ofSeconds(60)).download(URL, null)).isInstanceOf(FeedDownloader.Body.class);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(4));
    }

    @Test
    void givesUpAfterTheLastAttemptWithTheLastError() throws Exception {
        when(fetcher.get(eq(URL), anyMap())).thenReturn(response(500, Map.of()));

        assertThatThrownBy(() -> downloader(Duration.ofSeconds(60)).download(URL, null))
                .isInstanceOf(FeedFetchException.class).hasMessage("HTTP 500 fetching feed");
        verify(fetcher, times(3)).get(eq(URL), anyMap());
    }

    @Test
    void clientErrorsAndBlockedAddressesAreNotRetried() throws Exception {
        when(fetcher.get(eq(URL), anyMap())).thenReturn(response(404, Map.of()));
        assertThatThrownBy(() -> downloader(Duration.ofSeconds(60)).download(URL, null))
                .hasMessage("HTTP 404 fetching feed");

        when(fetcher.get(eq(URL), anyMap())).thenThrow(new FeedFetchException("Address not allowed"));
        assertThatThrownBy(() -> downloader(Duration.ofSeconds(60)).download(URL, null))
                .hasMessage("Address not allowed");
        assertThat(sleeps).isEmpty();
    }

    @Test
    void stopsRetryingWhenTheTimeBudgetWouldBeExceeded() throws Exception {
        when(fetcher.get(eq(URL), anyMap())).thenReturn(response(429, Map.of()));

        assertThatThrownBy(() -> downloader(Duration.ofSeconds(5)).download(URL, null))
                .hasMessage("HTTP 429 fetching feed");
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
        verify(fetcher, times(2)).get(eq(URL), anyMap());
    }
}
