package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.ValidationError;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * LRN-03 search, by keyword or (when turned on) by meaning. Keyword relevance ranking is the catalog's
 * job; semantic ranking is the vector search's. This validates, picks the mode and decorates the rows.
 */
public class SearchPodcastsHandler {

    public static final int MAX_KEYWORD_LENGTH = 200;
    /** Semantic search ranks at most this many items; pages are cut from them. */
    public static final int MAX_SEMANTIC_RESULTS = 100;
    static final String NO_MATCHES = "No podcasts found. Try fewer or broader keywords, or remove a filter.";
    static final String SEMANTIC_OFF = "Search by meaning is turned off. Use keyword search instead.";
    static final String SEMANTIC_INDEX_NOT_READY =
            "Search by meaning isn't ready yet. Try again in a minute, or use keyword search.";

    private final PodcastCatalog catalog;
    private final PodcastLists lists;
    private final EmbeddingProvider provider;
    private final VectorSearch vectorSearch;
    private final boolean semanticEnabled;

    /** Keyword search only. */
    public SearchPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        this(catalog, bookmarks, EmbeddingProvider.DISABLED, null, false);
    }

    /**
     * @param semanticEnabled the semantic search feature switch; it also needs embeddings turned on
     */
    public SearchPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks, EmbeddingProvider provider,
                                 VectorSearch vectorSearch, boolean semanticEnabled) {
        this.catalog = catalog;
        this.lists = new PodcastLists(bookmarks);
        this.provider = provider == null ? EmbeddingProvider.DISABLED : provider;
        this.vectorSearch = vectorSearch;
        this.semanticEnabled = semanticEnabled;
    }

    /** True when learners can search by meaning: the feature is turned on and embeddings are available. */
    public boolean semanticSearchAvailable() {
        return semanticEnabled && provider.isEnabled() && vectorSearch != null;
    }

    public Result<PageResult<PodcastListItem>> handle(SearchPodcastsQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        List<ValidationError> errors = new ArrayList<>();
        String keyword = Strings.trimToNull(query.keyword());
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            errors.add(new ValidationError("keyword", "Keyword must be at most " + MAX_KEYWORD_LENGTH + " characters."));
        }
        MediaType mediaType = null;
        String rawMediaType = Strings.trimToNull(query.mediaType());
        if (rawMediaType != null) {
            mediaType = switch (rawMediaType.toUpperCase(Locale.ROOT)) {
                case "VIDEO" -> MediaType.VIDEO;
                case "AUDIO" -> MediaType.AUDIO;
                default -> null;
            };
            if (mediaType == null) {
                errors.add(new ValidationError("mediaType", "Media type must be VIDEO or AUDIO."));
            }
        }
        SearchMode mode = SearchMode.KEYWORD;
        String rawMode = Strings.trimToNull(query.mode());
        if (rawMode != null) {
            mode = switch (rawMode.toUpperCase(Locale.ROOT)) {
                case "KEYWORD" -> SearchMode.KEYWORD;
                case "SEMANTIC" -> SearchMode.SEMANTIC;
                default -> null;
            };
            if (mode == null) {
                errors.add(new ValidationError("mode", "Search mode must be KEYWORD or SEMANTIC."));
            }
        }
        if (mode == SearchMode.SEMANTIC && keyword == null) {
            errors.add(new ValidationError("keyword", "Enter something to search for."));
        }
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }

        PageRequest pageRequest = PageRequest.of(query.page(), query.pageSize());
        PageResult<ListedPodcast> found;
        if (mode == SearchMode.SEMANTIC) {
            Result<PageResult<ListedPodcast>> semantic = semantic(keyword, query.sourceId(), mediaType, pageRequest);
            if (semantic.isFailure()) {
                return semantic.castFailure();
            }
            found = semantic.getValue();
        } else {
            found = catalog.search(new PodcastCatalog.SearchCriteria(keyword, query.sourceId(), mediaType), pageRequest);
        }
        PageResult<PodcastListItem> page = lists.rows(query.userId(), found);
        return page.totalItems() == 0 ? Result.ok(page, NO_MATCHES) : Result.ok(page);
    }

    /**
     * Ranks up to {@link #MAX_SEMANTIC_RESULTS} items by similarity, keeps the learner-visible ones that
     * pass the media type filter, and cuts the requested page from them, best match first.
     */
    private Result<PageResult<ListedPodcast>> semantic(String keyword, UUID sourceId, MediaType mediaType,
                                                       PageRequest pageRequest) {
        if (!semanticSearchAvailable()) {
            return Result.failure(ErrorType.UNAVAILABLE, SEMANTIC_OFF);
        }
        if (!vectorSearch.indexStatus().isQueryable()) {
            return Result.failure(ErrorType.UNAVAILABLE, SEMANTIC_INDEX_NOT_READY);
        }
        List<VectorSearch.VectorMatch> matches = vectorSearch.nearest(provider.embedQuery(keyword), provider.model(),
                MAX_SEMANTIC_RESULTS, new VectorSearch.VectorFilter(sourceId, false));
        Map<UUID, ListedPodcast> visible = catalog.findVisibleByIds(
                        matches.stream().map(VectorSearch.VectorMatch::contentItemId).toList()).stream()
                .collect(Collectors.toMap(p -> p.item().getId(), Function.identity(), (a, b) -> a));
        List<ListedPodcast> ranked = matches.stream()
                .map(m -> visible.get(m.contentItemId()))
                .filter(p -> p != null && (mediaType == null || p.item().getMediaType() == mediaType))
                .distinct()
                .toList();
        int from = (int) Math.min((long) pageRequest.page() * pageRequest.pageSize(), ranked.size());
        int to = Math.min(from + pageRequest.pageSize(), ranked.size());
        return Result.ok(new PageResult<>(ranked.subList(from, to), pageRequest.page(), pageRequest.pageSize(),
                ranked.size()));
    }
}
