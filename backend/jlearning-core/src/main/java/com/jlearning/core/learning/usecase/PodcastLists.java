package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.shared.PageResult;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Turns a page of catalog items into common list rows, with the learner's bookmark state. */
final class PodcastLists {

    private final BookmarkRepository bookmarks;

    PodcastLists(BookmarkRepository bookmarks) {
        this.bookmarks = bookmarks;
    }

    PageResult<PodcastListItem> rows(UUID userId, PageResult<ListedPodcast> page) {
        List<UUID> ids = page.items().stream().map(p -> p.item().getId()).toList();
        Set<UUID> bookmarked = ids.isEmpty() ? Set.of() : bookmarks.findBookmarkedItemIds(userId, ids);
        return page.map(p -> PodcastListItem.from(p, bookmarked.contains(p.item().getId())));
    }
}
