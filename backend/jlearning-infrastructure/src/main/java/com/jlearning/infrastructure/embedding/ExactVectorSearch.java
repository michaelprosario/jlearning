package com.jlearning.infrastructure.embedding;

import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.infrastructure.persistence.contentitem.ContentItemDocument;
import com.jlearning.infrastructure.persistence.embedding.ContentItemEmbeddingDocument;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Exact nearest-neighbour search computed in Java (docs/semanticSearch.md §8.2): reads every vector of
 * the model and scores it. For plain MongoDB without Atlas Search, and small catalogues (about 20 ms
 * for 10,000 items). Scores use Atlas's cosine scale, {@code (1 + cosine) / 2}, so they read the same
 * in both modes.
 */
public class ExactVectorSearch implements VectorSearch {

    static final int VISIBILITY_PAGE = 100;

    private final MongoTemplate mongo;

    public ExactVectorSearch(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<VectorMatch> nearest(float[] queryVector, String model, int limit, VectorFilter filter) {
        Document query = new Document("model", model);
        if (filter != null && filter.sourceId() != null) {
            query.append("sourceId", filter.sourceId());
        }
        List<VectorMatch> scored = new ArrayList<>();
        for (Document d : mongo.getCollection(ContentItemEmbeddingDocument.COLLECTION).find(query)
                .projection(new Document("contentItemId", 1).append("vector", 1))) {
            List<Number> numbers = d.getList("vector", Number.class);
            if (numbers.size() == queryVector.length) {
                scored.add(new VectorMatch(d.get("contentItemId", UUID.class),
                        VectorMath.atlasScore(VectorMath.cosine(queryVector, numbers))));
            }
        }
        scored.sort(Comparator.comparingDouble(VectorMatch::score).reversed());
        if (filter != null && filter.includeHidden()) {
            return scored.stream().limit(limit).toList();
        }
        return visibleOnly(scored, limit);
    }

    /** Walks the ranked list a page at a time, keeping items that are visible and from an active source. */
    private List<VectorMatch> visibleOnly(List<VectorMatch> ranked, int limit) {
        List<VectorMatch> kept = new ArrayList<>();
        for (int from = 0; from < ranked.size() && kept.size() < limit; from += VISIBILITY_PAGE) {
            List<VectorMatch> page = ranked.subList(from, Math.min(from + VISIBILITY_PAGE, ranked.size()));
            Set<UUID> visible = new HashSet<>();
            mongo.getCollection(ContentItemDocument.COLLECTION)
                    .find(new Document("_id", new Document("$in", page.stream().map(VectorMatch::contentItemId).toList()))
                            .append("visibility", ItemVisibility.VISIBLE.name())
                            .append("sourceActive", true))
                    .projection(new Document("_id", 1))
                    .forEach(d -> visible.add(d.get("_id", UUID.class)));
            for (VectorMatch match : page) {
                if (visible.contains(match.contentItemId()) && kept.size() < limit) {
                    kept.add(match);
                }
            }
        }
        return kept;
    }

    @Override
    public VectorIndexStatus indexStatus() {
        return VectorIndexStatus.NOT_APPLICABLE;
    }
}
