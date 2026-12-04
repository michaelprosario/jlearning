package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ADM-06: lets an admin try semantic search. Embeds the query with the same model used for content
 * items, asks the vector search for the nearest items and returns them in score order.
 */
public class SemanticSearchHandler {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 50;
    public static final int MAX_QUERY_LENGTH = 500;
    static final int SNIPPET_LENGTH = 240;

    private final EmbeddingProvider provider;
    private final VectorSearch search;
    private final ContentItemRepository items;
    private final ContentSourceRepository sources;

    public SemanticSearchHandler(EmbeddingProvider provider, VectorSearch search, ContentItemRepository items,
                                 ContentSourceRepository sources) {
        this.provider = provider == null ? EmbeddingProvider.DISABLED : provider;
        this.search = search;
        this.items = items;
        this.sources = sources;
    }

    public Result<SemanticSearchView> handle(SemanticSearchQuery query) {
        if (query == null) {
            return Result.invalid("query", "Enter something to search for.");
        }
        String text = query.query() == null ? "" : query.query().strip();
        int limit = query.limit() == null ? DEFAULT_LIMIT : query.limit();
        List<ValidationError> errors = new ArrayList<>();
        if (text.isEmpty()) {
            errors.add(new ValidationError("query", "Enter something to search for."));
        } else if (text.length() > MAX_QUERY_LENGTH) {
            errors.add(new ValidationError("query", "Use at most " + MAX_QUERY_LENGTH + " characters."));
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            errors.add(new ValidationError("limit", "Choose between 1 and " + MAX_LIMIT + " results."));
        }
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }
        if (query.sourceId() != null && sources.findById(query.sourceId()).isEmpty()) {
            return Result.notFound("Content source not found.");
        }
        if (!provider.isEnabled()) {
            return Result.failure(ErrorType.UNAVAILABLE, ContentEmbedder.DISABLED_MESSAGE);
        }
        VectorSearch.VectorIndexStatus index = search.indexStatus();
        if (!index.isQueryable()) {
            return Result.failure(ErrorType.UNAVAILABLE, index == VectorSearch.VectorIndexStatus.BUILDING
                    ? "The vector search index is still being built. Try again in a minute."
                    : "The vector search index doesn't exist yet. Restart the application to create it.");
        }

        long started = System.nanoTime();
        float[] vector = provider.embedQuery(text);
        List<VectorSearch.VectorMatch> matches = search.nearest(vector, provider.model(), limit,
                new VectorSearch.VectorFilter(query.sourceId(), query.includeHidden()));
        Map<UUID, ContentItem> found = items.findByIds(matches.stream().map(VectorSearch.VectorMatch::contentItemId)
                        .toList()).stream()
                .collect(Collectors.toMap(ContentItem::getId, Function.identity()));
        Map<UUID, String> sourceNames = new HashMap<>();
        List<SemanticSearchView.Match> results = new ArrayList<>();
        for (VectorSearch.VectorMatch match : matches) {
            ContentItem item = found.get(match.contentItemId());
            if (item == null) {
                continue; // the embedding outlived its item
            }
            String sourceName = sourceNames.computeIfAbsent(item.getSourceId(),
                    id -> sources.findById(id).map(ContentSource::getName).orElse(null));
            results.add(new SemanticSearchView.Match(item.getId(), item.getTitle(), item.getSourceId(), sourceName,
                    item.getContentDate(), item.getMediaType(), item.getVisibility(), match.score(),
                    snippet(item.getDescriptionText())));
        }
        long tookMs = (System.nanoTime() - started) / 1_000_000;
        return Result.ok(new SemanticSearchView(text, provider.model(), tookMs, results));
    }

    static String snippet(String text) {
        if (text == null) {
            return null;
        }
        String clean = text.strip().replaceAll("\\s+", " ");
        if (clean.length() <= SNIPPET_LENGTH) {
            return clean;
        }
        int cut = clean.lastIndexOf(' ', SNIPPET_LENGTH);
        return clean.substring(0, cut > SNIPPET_LENGTH / 2 ? cut : SNIPPET_LENGTH) + "…";
    }
}
