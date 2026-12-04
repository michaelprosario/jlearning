package com.jlearning.core.embedding.port;

import com.jlearning.core.embedding.domain.ContentItemEmbedding;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface ContentItemEmbeddingRepository {

    /** This model's embeddings of these items, keyed by content item ID. Items without one are left out. */
    Map<UUID, ContentItemEmbedding> findByContentItemIds(Collection<UUID> contentItemIds, String model);

    /** Stores the embedding, replacing any earlier one for the same {@code (contentItemId, model)}. */
    void upsert(ContentItemEmbedding embedding);

    long countByModel(String model);
}
