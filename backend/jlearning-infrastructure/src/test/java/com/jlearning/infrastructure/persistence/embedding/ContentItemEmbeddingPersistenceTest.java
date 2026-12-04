package com.jlearning.infrastructure.persistence.embedding;

import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ContentItemEmbeddingPersistenceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");

    private final ContentItemEmbedding embedding = new ContentItemEmbedding(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), "m@1", 3, "hash", new float[] {0.25f, -0.5f, 0.125f}, NOW);

    @Test
    void roundTripsThroughTheDocument() {
        ContentItemEmbeddingDocument document = ContentItemEmbeddingDocument.from(embedding);

        assertThat(document.getVector()).containsExactly(0.25, -0.5, 0.125);
        ContentItemEmbedding back = document.toDomain();
        assertThat(back.getId()).isEqualTo(embedding.getId());
        assertThat(back.getContentItemId()).isEqualTo(embedding.getContentItemId());
        assertThat(back.getSourceId()).isEqualTo(embedding.getSourceId());
        assertThat(back.getModel()).isEqualTo("m@1");
        assertThat(back.getTextHash()).isEqualTo("hash");
        assertThat(back.getVector()).containsExactly(0.25f, -0.5f, 0.125f);
        assertThat(back.getEmbeddedAt()).isEqualTo(NOW);
    }

    @Test
    void upsertsOnItemAndModelAndKeepsTheFirstRecordId() {
        assertThat(MongoContentItemEmbeddingRepository.keyOf(embedding).getQueryObject())
                .containsEntry("contentItemId", embedding.getContentItemId())
                .containsEntry("model", "m@1")
                .hasSize(2);

        Update update = MongoContentItemEmbeddingRepository.updateOf(ContentItemEmbeddingDocument.from(embedding));

        assertThat(update.getUpdateObject().get("$setOnInsert", org.bson.Document.class))
                .containsEntry("_id", embedding.getId());
        assertThat(update.getUpdateObject().get("$set", org.bson.Document.class))
                .containsKeys("sourceId", "dimensions", "textHash", "vector", "embeddedAt");
    }
}
