package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.shared.Result;

/** ADM-06: how many items are embedded and pending, and whether search is ready. */
public class GetEmbeddingStatusHandler {

    private final ContentEmbedder embedder;
    private final ContentItemRepository items;
    private final ContentItemEmbeddingRepository embeddings;
    private final VectorSearch search;

    public GetEmbeddingStatusHandler(ContentEmbedder embedder, ContentItemRepository items,
                                     ContentItemEmbeddingRepository embeddings, VectorSearch search) {
        this.embedder = embedder;
        this.items = items;
        this.embeddings = embeddings;
        this.search = search;
    }

    public Result<EmbeddingStatusView> handle(GetEmbeddingStatusQuery query) {
        boolean enabled = embedder.isEnabled();
        long embedded = enabled ? embeddings.countByModel(embedder.model()) : 0;
        VectorSearch.VectorIndexStatus index = enabled ? search.indexStatus() : VectorSearch.VectorIndexStatus.MISSING;
        return Result.ok(new EmbeddingStatusView(enabled, embedder.model(), embedder.dimensions(), items.countAll(),
                embedded, items.countNeedingEmbedding(), index, embedder.isRunning(), embedder.lastResult(),
                embedder.lastFinishedAt()));
    }
}
