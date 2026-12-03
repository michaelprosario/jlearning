package com.jlearning.infrastructure.ingestion;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings for the ingestion process (ING-01, ING-02).
 *
 * @param cron           when the daily run starts, as a Spring cron expression; "-" turns the schedule off
 * @param zone           time zone for {@code cron}
 * @param lockAtMostFor  how long the ingestion lock is held if the process dies without releasing it
 * @param sourceTimeout  time budget for fetching one source, including retries
 * @param maxAttempts    attempts per source for network errors, HTTP 429 and HTTP 5xx
 * @param initialBackoff wait before the first retry; doubled for each retry after that
 * @param log            the ingestion log (ADM-05)
 */
@ConfigurationProperties(prefix = "jlearning.ingestion")
public record IngestionProperties(String cron, String zone, Duration lockAtMostFor, Duration sourceTimeout,
                                  Integer maxAttempts, Duration initialBackoff, YouTube youtube,
                                  Log log) {

    public static final String DEFAULT_CRON = "0 0 2 * * *";

    public IngestionProperties {
        cron = cron == null || cron.isBlank() ? DEFAULT_CRON : cron;
        zone = zone == null || zone.isBlank() ? "UTC" : zone;
        lockAtMostFor = lockAtMostFor == null ? Duration.ofHours(2) : lockAtMostFor;
        sourceTimeout = sourceTimeout == null ? Duration.ofSeconds(60) : sourceTimeout;
        maxAttempts = maxAttempts == null || maxAttempts < 1 ? 3 : maxAttempts;
        initialBackoff = initialBackoff == null ? Duration.ofSeconds(2) : initialBackoff;
        youtube = youtube == null ? new YouTube(null, null) : youtube;
        log = log == null ? new Log(null, null) : log;
    }

    public static IngestionProperties defaults() {
        return new IngestionProperties(null, null, null, null, null, null, null, null);
    }

    /**
     * @param skipShorts   leave out YouTube Shorts (ING-02)
     * @param skipUpcoming leave out videos dated in the future, such as scheduled premieres and live streams
     */
    public record YouTube(Boolean skipShorts, Boolean skipUpcoming) {
        public YouTube {
            skipShorts = skipShorts == null || skipShorts;
            skipUpcoming = skipUpcoming == null || skipUpcoming;
        }
    }

    /**
     * @param enabled   false stores no ingestion log entries (searches return nothing)
     * @param retention how long entries are kept before MongoDB expires them; at least one day
     */
    public record Log(Boolean enabled, Duration retention) {

        public static final Duration DEFAULT_RETENTION = Duration.ofDays(90);

        public Log {
            enabled = enabled == null || enabled;
            retention = retention == null || retention.compareTo(Duration.ofDays(1)) < 0
                    ? DEFAULT_RETENTION : retention;
        }
    }
}
