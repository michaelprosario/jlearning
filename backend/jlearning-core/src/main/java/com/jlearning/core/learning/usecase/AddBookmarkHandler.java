package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.Set;

/** LRN-06. Idempotent: bookmarking an item twice keeps one bookmark and succeeds both times. */
public class AddBookmarkHandler {

    static final String ADDED = "Bookmarked.";

    private final PodcastCatalog catalog;
    private final BookmarkRepository bookmarks;
    private final IdGenerator ids;
    private final Clock clock;

    public AddBookmarkHandler(PodcastCatalog catalog, BookmarkRepository bookmarks, IdGenerator ids, Clock clock) {
        this.catalog = catalog;
        this.bookmarks = bookmarks;
        this.ids = ids;
        this.clock = clock;
    }

    public Result<BookmarkState> handle(AddBookmarkCommand command) {
        if (command == null || command.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        if (command.podcastId() == null) {
            return Result.invalid("podcastId", "Podcast ID is required.");
        }
        BookmarkState bookmarked = new BookmarkState(command.podcastId(), true);
        if (bookmarks.exists(command.userId(), command.podcastId())) {
            return Result.ok(bookmarked, ADDED);
        }
        // Only podcasts the learner can see may be bookmarked.
        if (catalog.filterVisible(Set.of(command.podcastId())).isEmpty()) {
            return Result.notFound(GetPodcastDetailsHandler.NOT_FOUND);
        }
        try {
            bookmarks.save(Bookmark.create(ids.newId(), command.userId(), command.podcastId(), clock.now()));
        } catch (UniqueConstraintViolationException e) {
            // A second request saved it first; the learner's intent is met.
        }
        return Result.ok(bookmarked, ADDED);
    }
}
