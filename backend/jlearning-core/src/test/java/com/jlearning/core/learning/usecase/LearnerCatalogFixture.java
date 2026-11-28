package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryBookmarkRepository;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import com.jlearning.core.support.InMemoryPodcastCatalog;
import com.jlearning.core.support.SequentialIds;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Shared in-memory catalog for the learner use case tests. */
final class LearnerCatalogFixture {

    static final Instant NOW = Instant.parse("2026-11-28T09:00:00Z");
    static final UUID LEARNER = UUID.fromString("00000000-0000-0000-0000-00000000aaaa");
    static final UUID OTHER_LEARNER = UUID.fromString("00000000-0000-0000-0000-00000000bbbb");

    final InMemoryContentSourceRepository sources = new InMemoryContentSourceRepository();
    final InMemoryContentItemRepository items = new InMemoryContentItemRepository();
    final InMemoryBookmarkRepository bookmarks = new InMemoryBookmarkRepository();
    final InMemoryPodcastCatalog catalog = new InMemoryPodcastCatalog(items, sources);
    final SequentialIds ids = new SequentialIds();
    final FixedClock clock = new FixedClock(NOW);

    ContentSource source(String name) {
        return sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
    }

    ContentItem audio(ContentSource source, String title, int daysAgo) {
        return item(source, title, daysAgo,
                Playback.enclosure("https://cdn.example.com/" + title.hashCode() + ".mp3", "audio/mpeg", 1000L));
    }

    ContentItem item(ContentSource source, String title, int daysAgo, Playback playback) {
        Instant published = NOW.minus(Duration.ofDays(daysAgo));
        FeedEntry entry = new FeedEntry("ext-" + title, title, "<p>About " + title + "</p>", "About " + title,
                published, playback, "https://example.com/" + title.hashCode(), null, Duration.ofMinutes(42),
                Set.of("java"));
        return items.save(ContentItem.fromFeedEntry(UUID.randomUUID(), source.getId(), entry, NOW));
    }
}
