package com.jlearning.infrastructure.embedding;

import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.infrastructure.persistence.contentitem.ContentItemDocument;
import com.jlearning.infrastructure.persistence.embedding.ContentItemEmbeddingDocument;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Semantic search with MongoDB Atlas Vector Search (docs/semanticSearch.md §8.2). Works on Atlas and on
 * the {@code mongodb/mongodb-atlas-local} image. The search pre-filters on the model (and source), then
 * joins back to {@code content_items} to drop hidden items and items of inactive sources, so visibility
 * is never copied onto embeddings. It over-fetches to leave room for the items the join drops.
 */
public class AtlasVectorSearch implements VectorSearch {

    static final int OVER_FETCH = 3;
    static final int CANDIDATES_PER_RESULT = 20;
    static final int MAX_CANDIDATES = 1000;

    private static final Logger log = LoggerFactory.getLogger(AtlasVectorSearch.class);

    private final MongoTemplate mongo;
    private final String indexName;

    public AtlasVectorSearch(MongoTemplate mongo, String indexName) {
        this.mongo = mongo;
        this.indexName = indexName;
    }

    @Override
    public List<VectorMatch> nearest(float[] queryVector, String model, int limit, VectorFilter filter) {
        List<VectorMatch> matches = new ArrayList<>();
        for (Document d : collection().aggregate(pipeline(queryVector, model, limit, filter, indexName))) {
            matches.add(new VectorMatch(d.get("contentItemId", UUID.class), d.get("score", Number.class).doubleValue()));
        }
        return matches;
    }

    static List<Document> pipeline(float[] queryVector, String model, int limit, VectorFilter filter,
                                   String indexName) {
        int fetch = Math.min(limit * OVER_FETCH, MAX_CANDIDATES);
        int candidates = Math.min(Math.max(limit * CANDIDATES_PER_RESULT, fetch), MAX_CANDIDATES);
        Document preFilter = new Document("model", model);
        if (filter != null && filter.sourceId() != null) {
            preFilter.append("sourceId", filter.sourceId());
        }
        List<Document> stages = new ArrayList<>();
        stages.add(new Document("$vectorSearch", new Document("index", indexName)
                .append("path", "vector")
                .append("queryVector", ContentItemEmbeddingDocument.toList(queryVector))
                .append("numCandidates", candidates)
                .append("limit", fetch)
                .append("filter", preFilter)));
        stages.add(new Document("$project", new Document("_id", 0).append("contentItemId", 1)
                .append("score", new Document("$meta", "vectorSearchScore"))));
        if (filter == null || !filter.includeHidden()) {
            stages.add(new Document("$lookup", new Document("from", ContentItemDocument.COLLECTION)
                    .append("localField", "contentItemId")
                    .append("foreignField", "_id")
                    .append("pipeline", List.of(new Document("$project",
                            new Document("visibility", 1).append("sourceActive", 1))))
                    .append("as", "item")));
            stages.add(new Document("$match", new Document("item.visibility", ItemVisibility.VISIBLE.name())
                    .append("item.sourceActive", true)));
            stages.add(new Document("$project", new Document("item", 0)));
        }
        stages.add(new Document("$limit", limit));
        return stages;
    }

    /**
     * READY when Atlas says the index is queryable, BUILDING while it exists but isn't yet, MISSING when
     * there is none or the server doesn't support search indexes.
     */
    @Override
    public VectorIndexStatus indexStatus() {
        try {
            for (Document index : collection().listSearchIndexes().name(indexName)) {
                return Boolean.TRUE.equals(index.getBoolean("queryable"))
                        ? VectorIndexStatus.READY : VectorIndexStatus.BUILDING;
            }
            return VectorIndexStatus.MISSING;
        } catch (RuntimeException e) {
            log.debug("Could not read the vector search index status", e);
            return VectorIndexStatus.MISSING;
        }
    }

    private MongoCollection<Document> collection() {
        return mongo.getCollection(ContentItemEmbeddingDocument.COLLECTION);
    }
}
