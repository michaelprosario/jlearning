package com.jlearning.core.catalog.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ContentSourceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private ContentSource source() {
        return ContentSource.create(UUID.randomUUID(), "  Java Talks ", " ", SourceType.RSS,
                new FeedLocator("https://example.com/feed", "https://example.com/feed"), true, NOW);
    }

    @Test
    void newSourcesAreActiveAndIngestible() {
        ContentSource source = source();
        assertThat(source.getName()).isEqualTo("Java Talks");
        assertThat(source.getDescription()).isNull();
        assertThat(source.getNameKey()).isEqualTo("java talks");
        assertThat(source.isIngestible()).isTrue();
        assertThat(source.getHealth().isUnhealthy()).isFalse();
    }

    @Test
    void deactivatingStopsIngestionButKeepsTheSetting() {
        ContentSource source = source();
        source.deactivate(NOW);
        assertThat(source.getStatus()).isEqualTo(SourceStatus.INACTIVE);
        assertThat(source.isIngestible()).isFalse();
        assertThat(source.isIngestionEnabled()).isTrue();

        source.reactivate(NOW);
        assertThat(source.isIngestible()).isTrue();
    }

    @Test
    void pausingIngestionKeepsTheSourceActive() {
        ContentSource source = source();
        source.setIngestionEnabled(false, NOW);
        assertThat(source.isActive()).isTrue();
        assertThat(source.isIngestible()).isFalse();
    }

    @Test
    void changingTheFeedClearsHttpCacheHints() {
        ContentSource source = source();
        source.recordIngestionSuccess(LastResult.SUCCEEDED, new HttpCacheHints("\"etag\"", null), NOW);
        source.changeFeed(SourceType.ATOM, new FeedLocator("https://example.com/atom", "https://example.com/atom"), NOW);
        assertThat(source.getCacheHints()).isEqualTo(HttpCacheHints.none());
    }

    @Test
    void threeFailuresInARowMakeTheSourceUnhealthyAndASuccessResetsIt() {
        ContentSource source = source();
        source.recordIngestionFailure("HTTP 500", NOW);
        source.recordIngestionFailure("HTTP 500", NOW);
        assertThat(source.getHealth().isUnhealthy()).isFalse();
        source.recordIngestionFailure("HTTP 500", NOW);
        assertThat(source.getHealth().isUnhealthy()).isTrue();
        assertThat(source.getHealth().lastError()).isEqualTo("HTTP 500");

        source.recordIngestionSuccess(LastResult.SUCCEEDED, null, NOW);
        assertThat(source.getHealth().isUnhealthy()).isFalse();
        assertThat(source.getHealth().lastSuccessAt()).isEqualTo(NOW);
    }
}
