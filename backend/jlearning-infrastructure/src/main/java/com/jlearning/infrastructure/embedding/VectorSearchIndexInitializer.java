package com.jlearning.infrastructure.embedding;

import com.jlearning.infrastructure.persistence.embedding.ContentItemEmbeddingDocument;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.SearchIndexModel;
import com.mongodb.client.model.SearchIndexType;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.List;

/**
 * Creates the Atlas Vector Search index on {@code content_item_embeddings.vector} at startup
 * (docs/semanticSearch.md §5.2), with {@code model} and {@code sourceId} as filter fields. Atlas
 * builds it in the background; the admin page shows BUILDING until it is queryable. If an index
 * already exists with a different number of dimensions, startup fails: a model swap mustn't quietly
 * break search.
 */
public class VectorSearchIndexInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(VectorSearchIndexInitializer.class);

    private final MongoTemplate mongo;
    private final String indexName;
    private final int dimensions;
    private final boolean active;

    /** @param active false does nothing: embeddings are off or exact search is used */
    public VectorSearchIndexInitializer(MongoTemplate mongo, String indexName, int dimensions, boolean active) {
        this.mongo = mongo;
        this.indexName = indexName;
        this.dimensions = dimensions;
        this.active = active;
    }

    @Override
    public void afterPropertiesSet() {
        if (!active) {
            return;
        }
        if (!mongo.collectionExists(ContentItemEmbeddingDocument.COLLECTION)) {
            mongo.createCollection(ContentItemEmbeddingDocument.COLLECTION);
        }
        MongoCollection<Document> collection = mongo.getCollection(ContentItemEmbeddingDocument.COLLECTION);
        Document existing;
        try {
            existing = collection.listSearchIndexes().name(indexName).first();
        } catch (RuntimeException e) {
            throw new IllegalStateException("This MongoDB server doesn't support vector search indexes ("
                    + e.getMessage() + "). Use MongoDB Atlas or the mongodb/mongodb-atlas-local image, or set "
                    + "VECTOR_SEARCH_MODE=exact.", e);
        }
        if (existing == null) {
            collection.createSearchIndexes(List.of(new SearchIndexModel(indexName, definition(dimensions),
                    SearchIndexType.vectorSearch())));
            log.info("Vector search index {} requested ({} dimensions); MongoDB builds it in the background",
                    indexName, dimensions);
            return;
        }
        Integer existingDimensions = dimensionsOf(existing);
        if (existingDimensions != null && existingDimensions != dimensions) {
            throw new IllegalStateException("Vector search index " + indexName + " has " + existingDimensions
                    + " dimensions but the embedding model produces " + dimensions + ". Drop the index (it is "
                    + "recreated at startup) or change the model back.");
        }
        log.info("Vector search index {} found ({})", indexName, existing.getString("status"));
    }

    static Document definition(int dimensions) {
        return new Document("fields", List.of(
                new Document("type", "vector").append("path", "vector").append("numDimensions", dimensions)
                        .append("similarity", "cosine"),
                new Document("type", "filter").append("path", "model"),
                new Document("type", "filter").append("path", "sourceId")));
    }

    static Integer dimensionsOf(Document index) {
        Document definition = index.get("latestDefinition", Document.class);
        if (definition == null) {
            return null;
        }
        for (Document field : definition.getList("fields", Document.class, List.of())) {
            if ("vector".equals(field.getString("type"))) {
                Object n = field.get("numDimensions");
                return n instanceof Number number ? number.intValue() : null;
            }
        }
        return null;
    }
}
