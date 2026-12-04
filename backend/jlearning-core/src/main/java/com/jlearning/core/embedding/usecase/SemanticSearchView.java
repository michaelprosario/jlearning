package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.catalog.domain.MediaType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** ADM-06 semantic search results, best match first. */
public record SemanticSearchView(String query, String model, long tookMs, List<Match> results) {

    /** @param score similarity to the query; higher is closer */
    public record Match(UUID contentItemId, String title, UUID sourceId, String sourceName, Instant contentDate,
                        MediaType mediaType, ItemVisibility visibility, double score, String descriptionSnippet) {
    }
}
