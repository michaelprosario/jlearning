package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * LRN-07. Bookmarks of hidden items or of inactive sources are kept (they come back if the item
 * does) but left out of the list, and the page count covers only what the learner can see.
 */
public class GetMyBookmarksHandler {

    static final String EMPTY = "You haven't bookmarked any podcasts yet.";

    private final BookmarkRepository bookmarks;
    private final PodcastCatalog catalog;

    public GetMyBookmarksHandler(BookmarkRepository bookmarks, PodcastCatalog catalog) {
        this.bookmarks = bookmarks;
        this.catalog = catalog;
    }

    public Result<PageResult<PodcastListItem>> handle(GetMyBookmarksQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        PageRequest page = PageRequest.of(query.page(), query.pageSize());

        List<UUID> newestFirst = bookmarks.findItemIdsNewestFirst(query.userId());
        Set<UUID> visible = newestFirst.isEmpty() ? Set.of() : catalog.filterVisible(newestFirst);
        List<UUID> shown = newestFirst.stream().filter(visible::contains).toList();
        List<UUID> pageIds = shown.stream()
                .skip((long) page.page() * page.pageSize())
                .limit(page.pageSize())
                .toList();

        Map<UUID, ListedPodcast> loaded = pageIds.isEmpty() ? Map.of() : catalog.findVisibleByIds(pageIds).stream()
                .collect(Collectors.toMap(p -> p.item().getId(), Function.identity(), (a, b) -> a));
        List<PodcastListItem> rows = pageIds.stream()
                .map(loaded::get)
                .filter(Objects::nonNull) // hidden between the two reads
                .map(p -> PodcastListItem.from(p, true))
                .toList();

        PageResult<PodcastListItem> result = new PageResult<>(rows, page.page(), page.pageSize(), shown.size());
        return shown.isEmpty() ? Result.ok(result, EMPTY) : Result.ok(result);
    }
}
