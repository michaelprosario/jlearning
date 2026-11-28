package com.jlearning.core.catalog.domain;

import com.jlearning.core.support.Entries;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeedEntryTest {

    @Test
    void anExternalIdIsRequired() {
        assertThatThrownBy(() -> new FeedEntry("  ", "t", null, null, null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingValuesGetSafeDefaults() {
        FeedEntry e = new FeedEntry("id-1", " ", null, null, null, null, "javascript:x", "ftp://x/y.png",
                Duration.ZERO, null);

        assertThat(e.title()).isEqualTo(FeedEntry.UNTITLED);
        assertThat(e.playback().kind()).isEqualTo(PlaybackKind.LINK_ONLY);
        assertThat(e.originalUrl()).isNull();
        assertThat(e.thumbnailUrl()).isNull();
        assertThat(e.duration()).isNull();
        assertThat(e.tags()).isEmpty();
    }

    @Test
    void tagsAreNormalizedAndCapped() {
        List<String> many = new java.util.ArrayList<>(Arrays.asList(" Java ", "java", "Clean  Architecture", "", null,
                "x".repeat(FeedEntry.MAX_TAG_LENGTH + 1)));
        for (int i = 0; i < 40; i++) {
            many.add("tag" + i);
        }

        Set<String> tags = FeedEntry.normalizeTags(many);

        assertThat(tags).startsWith("java", "clean architecture").hasSize(FeedEntry.MAX_TAGS);
    }

    @Test
    void veryLongExternalIdsAreHashed() {
        FeedEntry e = new FeedEntry("x".repeat(2000), "t", null, null, null, null, null, null, null, null);

        assertThat(e.externalId()).startsWith("sha256:").hasSize(7 + 64);
    }

    @Test
    void fallbackIdIsStableAndDependsOnLinkAndDate() {
        Instant date = Instant.parse("2026-11-20T10:00:00Z");
        String a = FeedEntry.fallbackExternalId("https://example.com/1", date, "Ep 1");

        assertThat(a).isEqualTo(FeedEntry.fallbackExternalId("https://example.com/1", date, "Ep 1"));
        assertThat(a).isNotEqualTo(FeedEntry.fallbackExternalId("https://example.com/2", date, "Ep 1"));
        assertThat(FeedEntry.fallbackExternalId(" ", null, null)).isNull();
    }

    @Test
    void contentHashChangesWithContentButNotWithTagOrder() {
        FeedEntry e = Entries.audio("ep1", "Episode 1");

        assertThat(e.contentHash()).isEqualTo(Entries.audio("ep1", "Episode 1").contentHash());
        assertThat(Entries.withTitle(e, "Episode 1 (fixed)").contentHash()).isNotEqualTo(e.contentHash());
        assertThat(Entries.withTags(e, Set.of("a", "b")).contentHash())
                .isEqualTo(Entries.withTags(e, new java.util.LinkedHashSet<>(List.of("b", "a"))).contentHash());
    }
}
