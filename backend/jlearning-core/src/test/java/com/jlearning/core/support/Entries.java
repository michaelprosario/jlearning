package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.Playback;

import java.time.Instant;
import java.util.Set;

/** Builds feed entries for tests. */
public final class Entries {

    public static final Instant PUBLISHED = Instant.parse("2026-11-20T10:00:00Z");

    private Entries() {
    }

    public static FeedEntry audio(String externalId, String title) {
        return new FeedEntry(externalId, title, "<p>About " + title + "</p>", "About " + title, PUBLISHED,
                Playback.enclosure("https://cdn.example.com/" + externalId + ".mp3", "audio/mpeg", 1000L),
                "https://example.com/" + externalId, null, null, Set.of("java"));
    }

    public static FeedEntry withTitle(FeedEntry e, String title) {
        return new FeedEntry(e.externalId(), title, e.description(), e.descriptionText(), e.publishedAt(),
                e.playback(), e.originalUrl(), e.thumbnailUrl(), e.duration(), e.tags());
    }

    public static FeedEntry withTags(FeedEntry e, Set<String> tags) {
        return new FeedEntry(e.externalId(), e.title(), e.description(), e.descriptionText(), e.publishedAt(),
                e.playback(), e.originalUrl(), e.thumbnailUrl(), e.duration(), tags);
    }
}
