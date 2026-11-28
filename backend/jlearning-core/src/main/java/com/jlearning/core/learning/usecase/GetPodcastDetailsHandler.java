package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.Result;

import java.util.Optional;

/**
 * LRN-08. A podcast that doesn't exist, is hidden, or belongs to an inactive source is "not found",
 * so learners can't tell those cases apart. Similar content (LRN-09) arrives with embeddings.
 */
public class GetPodcastDetailsHandler {

    static final String NOT_FOUND = "Podcast not found.";

    private final PodcastCatalog catalog;
    private final BookmarkRepository bookmarks;

    public GetPodcastDetailsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        this.catalog = catalog;
        this.bookmarks = bookmarks;
    }

    public Result<PodcastDetails> handle(GetPodcastDetailsQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        if (query.podcastId() == null) {
            return Result.invalid("podcastId", "Podcast ID is required.");
        }
        Optional<ListedPodcast> found = catalog.findVisible(query.podcastId());
        if (found.isEmpty()) {
            return Result.notFound(NOT_FOUND);
        }
        boolean bookmarked = bookmarks.exists(query.userId(), query.podcastId());
        return Result.ok(PodcastDetails.from(found.get(), bookmarked));
    }
}
