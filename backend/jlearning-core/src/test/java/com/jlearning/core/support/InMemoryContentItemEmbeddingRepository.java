package com.jlearning.core.support;

import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Keyed by {@code (contentItemId, model)}, like the unique index in MongoDB. */
public class InMemoryContentItemEmbeddingRepository implements ContentItemEmbeddingRepository {

    public final Map<String, ContentItemEmbedding> embeddings = new LinkedHashMap<>();
    public int upserts;
    /** When true, every upsert throws, to simulate a storage error. */
    public boolean failUpserts;

    @Override
    public Map<UUID, ContentItemEmbedding> findByContentItemIds(Collection<UUID> contentItemIds, String model) {
        Map<UUID, ContentItemEmbedding> found = new LinkedHashMap<>();
        for (UUID id : contentItemIds) {
            ContentItemEmbedding e = embeddings.get(key(id, model));
            if (e != null) {
                found.put(id, e);
            }
        }
        return found;
    }

    @Override
    public void upsert(ContentItemEmbedding embedding) {
        if (failUpserts) {
            throw new IllegalStateException("database unavailable");
        }
        upserts++;
        embeddings.put(key(embedding.getContentItemId(), embedding.getModel()), embedding);
    }

    @Override
    public long countByModel(String model) {
        return embeddings.values().stream().filter(e -> e.getModel().equals(model)).count();
    }

    public ContentItemEmbedding get(UUID contentItemId, String model) {
        return embeddings.get(key(contentItemId, model));
    }

    private static String key(UUID id, String model) {
        return id + "|" + model;
    }
}
