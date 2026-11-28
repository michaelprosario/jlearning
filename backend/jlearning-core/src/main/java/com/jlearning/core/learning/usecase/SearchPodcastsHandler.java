package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.ValidationError;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** LRN-03 keyword search. Relevance ranking is the catalog's job; this validates and decorates. */
public class SearchPodcastsHandler {

    public static final int MAX_KEYWORD_LENGTH = 200;
    static final String NO_MATCHES = "No podcasts found. Try fewer or broader keywords, or remove a filter.";

    private final PodcastCatalog catalog;
    private final PodcastLists lists;

    public SearchPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        this.catalog = catalog;
        this.lists = new PodcastLists(bookmarks);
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
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }

        PageResult<PodcastListItem> page = lists.rows(query.userId(), catalog.search(
                new PodcastCatalog.SearchCriteria(keyword, query.sourceId(), mediaType),
                PageRequest.of(query.page(), query.pageSize())));
        return page.totalItems() == 0 ? Result.ok(page, NO_MATCHES) : Result.ok(page);
    }
}
