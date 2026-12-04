package com.jlearning.infrastructure.persistence.embedding;

import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Repository
public class MongoContentItemEmbeddingRepository implements ContentItemEmbeddingRepository {

    public static final String ITEM_MODEL_INDEX = "ux_content_item_embeddings_item_model";

    private final MongoTemplate mongo;

    public MongoContentItemEmbeddingRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public Map<UUID, ContentItemEmbedding> findByContentItemIds(Collection<UUID> contentItemIds, String model) {
        Map<UUID, ContentItemEmbedding> found = new LinkedHashMap<>();
        if (contentItemIds.isEmpty()) {
            return found;
        }
        Query query = new Query(Criteria.where("contentItemId").in(contentItemIds).and("model").is(model));
        mongo.find(query, ContentItemEmbeddingDocument.class)
                .forEach(d -> found.put(d.getContentItemId(), d.toDomain()));
        return found;
    }

    /**
     * Upserts on {@code (contentItemId, model)}, so a replaced embedding keeps its record ID. Two
     * passes racing to insert the same pair both succeed: MongoDB retries the loser as an update.
     */
    @Override
    public void upsert(ContentItemEmbedding embedding) {
        Query query = keyOf(embedding);
        Update update = updateOf(ContentItemEmbeddingDocument.from(embedding));
        try {
            mongo.upsert(query, update, ContentItemEmbeddingDocument.class);
        } catch (DuplicateKeyException e) {
            mongo.upsert(query, update, ContentItemEmbeddingDocument.class);
        }
    }

    @Override
    public long countByModel(String model) {
        return mongo.count(new Query(Criteria.where("model").is(model)), ContentItemEmbeddingDocument.class);
    }

    static Query keyOf(ContentItemEmbedding embedding) {
        return new Query(Criteria.where("contentItemId").is(embedding.getContentItemId())
                .and("model").is(embedding.getModel()));
    }

    static Update updateOf(ContentItemEmbeddingDocument d) {
        return new Update()
                .setOnInsert("_id", d.getId())
                .set("sourceId", d.getSourceId())
                .set("dimensions", d.getDimensions())
                .set("textHash", d.getTextHash())
                .set("vector", d.getVector())
                .set("embeddedAt", d.getEmbeddedAt());
    }
}
