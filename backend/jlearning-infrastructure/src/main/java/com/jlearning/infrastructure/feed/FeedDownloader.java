package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Downloads a feed for ingestion (ING-01, ING-03): sends {@code If-None-Match} and
 * {@code If-Modified-Since} from the last run, and retries network errors, HTTP 429 and HTTP 5xx
 * with exponential backoff, within the per-source time budget. SSRF protection and the size cap
 * come from {@link SafeHttpFetcher}.
 */
@Component
public class FeedDownloader {

    private static final Logger log = LoggerFactory.getLogger(FeedDownloader.class);

    /** The result of a download that did not fail. */
    public sealed interface Download {
    }

    public record Body(byte[] bytes, String contentType, HttpCacheHints cacheHints) implements Download {
    }

    public record NotModified(HttpCacheHints cacheHints) implements Download {
    }

    /** Seam for tests, so retries don't really wait. */
    @FunctionalInterface
    interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final SafeHttpFetcher fetcher;
    private final IngestionProperties properties;
    private final Clock clock;
    private final Sleeper sleeper;

    @Autowired
    public FeedDownloader(SafeHttpFetcher fetcher, IngestionProperties properties, Clock clock) {
        this(fetcher, properties, clock, d -> Thread.sleep(d.toMillis()));
    }

    FeedDownloader(SafeHttpFetcher fetcher, IngestionProperties properties, Clock clock, Sleeper sleeper) {
        this.fetcher = fetcher;
        this.properties = properties;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    public Download download(String url, HttpCacheHints previous) throws FeedFetchException {
        Map<String, String> headers = conditionalHeaders(previous);
        Instant deadline = clock.now().plus(properties.sourceTimeout());
        FeedFetchException last = null;

        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                SafeHttpFetcher.FetchResponse response = fetcher.get(url, headers);
                int status = response.statusCode();
                if (status == 304) {
                    return new NotModified(merge(previous, hintsFrom(response)));
                }
                if (status >= 200 && status < 300) {
                    return new Body(response.body(), response.contentType(), hintsFrom(response));
                }
                String error = "HTTP " + status + " fetching feed";
                if (status != 429 && status < 500) {
                    throw new FeedFetchException(error);
                }
                last = new FeedFetchException(error, null, true);
            } catch (FeedFetchException e) {
                if (!e.isRetryable()) {
                    throw e;
                }
                last = e;
            }

            if (attempt == properties.maxAttempts()) {
                break;
            }
            Duration backoff = properties.initialBackoff().multipliedBy(1L << (attempt - 1));
            if (clock.now().plus(backoff).isAfter(deadline)) {
                log.info("Giving up on {} after {} attempt(s): time budget used", url, attempt);
                break;
            }
            log.info("Retrying {} in {} after: {}", url, backoff, last.getMessage());
            try {
                sleeper.sleep(backoff);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FeedFetchException("Ingestion was interrupted", e);
            }
        }
        throw last;
    }

    private static Map<String, String> conditionalHeaders(HttpCacheHints hints) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (hints != null && !Strings.isBlank(hints.etag())) {
            headers.put("If-None-Match", hints.etag());
        }
        if (hints != null && !Strings.isBlank(hints.lastModified())) {
            headers.put("If-Modified-Since", hints.lastModified());
        }
        return headers;
    }

    private static HttpCacheHints hintsFrom(SafeHttpFetcher.FetchResponse response) {
        return new HttpCacheHints(response.header("ETag").orElse(null), response.header("Last-Modified").orElse(null));
    }

    /** A 304 may omit the validators; keep the ones we sent in that case. */
    private static HttpCacheHints merge(HttpCacheHints previous, HttpCacheHints fresh) {
        HttpCacheHints old = previous == null ? HttpCacheHints.none() : previous;
        return new HttpCacheHints(fresh.etag() != null ? fresh.etag() : old.etag(),
                fresh.lastModified() != null ? fresh.lastModified() : old.lastModified());
    }
}
