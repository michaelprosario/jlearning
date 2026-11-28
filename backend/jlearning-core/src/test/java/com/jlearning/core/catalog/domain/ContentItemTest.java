package com.jlearning.core.catalog.domain;

import com.jlearning.core.support.Entries;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContentItemTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(86_400);
    private static final UUID SOURCE = UUID.randomUUID();

    private ContentItem newItem(FeedEntry entry) {
        return ContentItem.fromFeedEntry(UUID.randomUUID(), SOURCE, entry, NOW);
    }

    @Test
    void aNewItemIsVisibleAndWaitsForItsEmbedding() {
        ContentItem item = newItem(Entries.audio("ep1", "Episode 1"));

        assertThat(item.getVisibility()).isEqualTo(ItemVisibility.VISIBLE);
        assertThat(item.isNeedsEmbedding()).isTrue();
        assertThat(item.getMediaType()).isEqualTo(MediaType.AUDIO);
        assertThat(item.getContentDate()).isEqualTo(Entries.PUBLISHED);
        assertThat(item.getFirstIngestedAt()).isEqualTo(NOW);
    }

    @Test
    void anEntryWithoutADateUsesTheImportTime() {
        FeedEntry undated = new FeedEntry("ep1", "Episode 1", null, null, null, null, null, null, null, null);

        assertThat(newItem(undated).getContentDate()).isEqualTo(NOW);
    }

    @Test
    void anUnchangedEntryIsSkippedAndLeavesTheItemAlone() {
        FeedEntry entry = Entries.audio("ep1", "Episode 1");
        ContentItem item = newItem(entry);

        assertThat(item.applyFeedEntry(entry, LATER)).isEqualTo(UpsertOutcome.SKIPPED);
        assertThat(item.getLastIngestedAt()).isEqualTo(NOW);
    }

    @Test
    void aChangedEntryUpdatesTheItemAndFlagsItForReEmbedding() {
        ContentItem item = newItem(Entries.audio("ep1", "Episode 1"));
        FeedEntry changed = Entries.withTitle(Entries.audio("ep1", "Episode 1"), "Episode 1: Renamed");

        assertThat(item.applyFeedEntry(changed, LATER)).isEqualTo(UpsertOutcome.UPDATED);
        assertThat(item.getTitle()).isEqualTo("Episode 1: Renamed");
        assertThat(item.isNeedsEmbedding()).isTrue();
        assertThat(item.getLastIngestedAt()).isEqualTo(LATER);
        assertThat(item.applyFeedEntry(changed, LATER)).isEqualTo(UpsertOutcome.SKIPPED);
    }

    @Test
    void adminOverriddenTagsSurviveReIngestion() {
        FeedEntry entry = Entries.audio("ep1", "Episode 1");
        ContentItem item = newItem(entry);
        item.overrideTags(Set.of("Curated"), NOW);

        FeedEntry changed = Entries.withTags(Entries.withTitle(entry, "New title"), Set.of("feed-tag"));
        assertThat(item.applyFeedEntry(changed, LATER)).isEqualTo(UpsertOutcome.UPDATED);

        assertThat(item.getTitle()).isEqualTo("New title");
        assertThat(item.getTags()).containsExactly("curated");
        assertThat(item.getAdminOverrides()).containsExactly(OverridableField.TAGS);
    }

    @Test
    void anOverrideAloneDoesNotMakeTheNextRunReportAnUpdate() {
        FeedEntry entry = Entries.audio("ep1", "Episode 1");
        ContentItem item = newItem(entry);
        item.overrideTags(Set.of("curated"), NOW);

        assertThat(item.applyFeedEntry(entry, LATER)).isEqualTo(UpsertOutcome.SKIPPED);
    }

    @Test
    void hiddenItemsStayHiddenWhenReIngested() {
        ContentItem item = newItem(Entries.audio("ep1", "Episode 1"));
        item.hide(NOW);

        item.applyFeedEntry(Entries.withTitle(Entries.audio("ep1", "Episode 1"), "Changed"), LATER);

        assertThat(item.getVisibility()).isEqualTo(ItemVisibility.HIDDEN);
    }

    @Test
    void anEntryForAnotherItemIsRejected() {
        ContentItem item = newItem(Entries.audio("ep1", "Episode 1"));

        assertThatThrownBy(() -> item.applyFeedEntry(Entries.audio("ep2", "Episode 2"), LATER))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
