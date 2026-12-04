package com.jlearning.core.embedding.domain;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.shared.Hashes;
import com.jlearning.core.support.Entries;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EmbeddingTextTest {

    @Test
    void joinsTitleAndHtmlFreeDescriptionWithAPipe() {
        ContentItem item = ContentItem.fromFeedEntry(UUID.randomUUID(), UUID.randomUUID(),
                Entries.audio("ep-1", "Dependency injection"), Instant.now());

        EmbeddingText text = EmbeddingText.of(item);

        assertThat(text.text()).isEqualTo("Dependency injection|About Dependency injection");
        assertThat(text.hash()).isEqualTo(Hashes.sha256Hex("Dependency injection|About Dependency injection"));
    }

    @Test
    void stripsSurroundingWhitespace() {
        assertThat(EmbeddingText.of("  Spring Boot \n", "\t Auto-configuration  ").text())
                .isEqualTo("Spring Boot|Auto-configuration");
    }

    @Test
    void aMissingDescriptionLeavesTheTitleAndThePipe() {
        assertThat(EmbeddingText.of("Records in Java", null).text()).isEqualTo("Records in Java|");
        assertThat(EmbeddingText.of("Records in Java", "   ").text()).isEqualTo("Records in Java|");
    }

    @Test
    void theSameTextGivesTheSameHashAndDifferentTextADifferentOne() {
        assertThat(EmbeddingText.of("A", "B").hash()).isEqualTo(EmbeddingText.of(" A", "B ").hash());
        assertThat(EmbeddingText.of("A", "B").hash()).isNotEqualTo(EmbeddingText.of("A", "C").hash());
        assertThat(EmbeddingText.of("A|B", "").hash()).isNotEqualTo(EmbeddingText.of("A", "B").hash());
    }
}
