package com.jlearning.core.embedding.domain;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.support.Entries;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContentItemEmbeddingTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");
    private final ContentItem item = ContentItem.fromFeedEntry(UUID.randomUUID(), UUID.randomUUID(),
            Entries.audio("ep-1", "Virtual threads"), NOW);

    @Test
    void linksToItsContentItemAndSource() {
        EmbeddingText text = EmbeddingText.of(item);
        ContentItemEmbedding e = ContentItemEmbedding.create(UUID.randomUUID(), item, text, "m@1",
                new float[] {0.6f, 0.8f}, NOW);

        assertThat(e.getContentItemId()).isEqualTo(item.getId());
        assertThat(e.getSourceId()).isEqualTo(item.getSourceId());
        assertThat(e.getDimensions()).isEqualTo(2);
        assertThat(e.getTextHash()).isEqualTo(text.hash());
        assertThat(e.getVector()).containsExactly(0.6f, 0.8f);
    }

    @Test
    void isCurrentOnlyForTheSameTextAndModel() {
        EmbeddingText text = EmbeddingText.of(item);
        ContentItemEmbedding e = ContentItemEmbedding.create(UUID.randomUUID(), item, text, "m@1",
                new float[] {1f}, NOW);

        assertThat(e.isCurrentFor(text, "m@1")).isTrue();
        assertThat(e.isCurrentFor(text, "m@2")).isFalse();
        assertThat(e.isCurrentFor(EmbeddingText.of("Virtual threads", "Changed"), "m@1")).isFalse();
    }

    @Test
    void rejectsAVectorOfTheWrongLength() {
        assertThatThrownBy(() -> new ContentItemEmbedding(UUID.randomUUID(), item.getId(), item.getSourceId(), "m",
                3, "h", new float[] {1f, 2f}, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ContentItemEmbedding.create(UUID.randomUUID(), item, EmbeddingText.of(item), "m",
                new float[0], NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theVectorCannotBeChangedFromOutside() {
        float[] vector = {1f, 2f};
        ContentItemEmbedding e = ContentItemEmbedding.create(UUID.randomUUID(), item, EmbeddingText.of(item), "m",
                vector, NOW);
        vector[0] = 9f;
        e.getVector()[1] = 9f;

        assertThat(e.getVector()).containsExactly(1f, 2f);
    }
}
