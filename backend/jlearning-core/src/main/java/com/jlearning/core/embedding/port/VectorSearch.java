package com.jlearning.core.embedding.port;

import java.util.List;
import java.util.UUID;

/** Port for nearest-neighbour search over content item embeddings (ADM-06, later LRN-03 and LRN-09). */
public interface VectorSearch {

    /**
     * The items whose embeddings by {@code model} are closest to {@code queryVector}, best first. Hidden
     * items and items of inactive sources are left out unless {@code filter.includeHidden()}.
     */
    List<VectorMatch> nearest(float[] queryVector, String model, int limit, VectorFilter filter);

    VectorIndexStatus indexStatus();

    /** @param score similarity, higher is closer */
    record VectorMatch(UUID contentItemId, double score) {
    }

    /** @param sourceId only this source's items; null for every source */
    record VectorFilter(UUID sourceId, boolean includeHidden) {
    }

    enum VectorIndexStatus {
        /** The index can be queried. */
        READY,
        /** The index exists but is still being built. */
        BUILDING,
        /** There is no vector index yet. */
        MISSING,
        /** This search doesn't use an index (exact search). */
        NOT_APPLICABLE;

        public boolean isQueryable() {
            return this == READY || this == NOT_APPLICABLE;
        }
    }
}
