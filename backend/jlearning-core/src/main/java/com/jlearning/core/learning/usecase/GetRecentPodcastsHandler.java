package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

/** LRN-04: the learner's landing view, newest podcasts first. */
public class GetRecentPodcastsHandler {

    static final String EMPTY = "No podcasts yet. New episodes appear here after the next ingestion run.";

    private final PodcastCatalog catalog;
    private final PodcastLists lists;

    public GetRecentPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        this.catalog = catalog;
        this.lists = new PodcastLists(bookmarks);
    }

    public Result<PageResult<PodcastListItem>> handle(GetRecentPodcastsQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        PageResult<PodcastListItem> page = lists.rows(query.userId(),
                catalog.recent(PageRequest.of(query.page(), query.pageSize())));
        return page.totalItems() == 0 ? Result.ok(page, EMPTY) : Result.ok(page);
    }
}
