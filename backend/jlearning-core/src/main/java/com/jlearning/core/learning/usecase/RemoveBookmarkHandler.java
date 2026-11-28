package com.jlearning.core.learning.usecase;

import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.shared.Result;

/**
 * LRN-06. Idempotent, and works even if the item has since been hidden or its source deactivated,
 * so a learner can always tidy up their bookmarks.
 */
public class RemoveBookmarkHandler {

    static final String REMOVED = "Bookmark removed.";

    private final BookmarkRepository bookmarks;

    public RemoveBookmarkHandler(BookmarkRepository bookmarks) {
        this.bookmarks = bookmarks;
    }

    public Result<BookmarkState> handle(RemoveBookmarkCommand command) {
        if (command == null || command.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        if (command.podcastId() == null) {
            return Result.invalid("podcastId", "Podcast ID is required.");
        }
        bookmarks.delete(command.userId(), command.podcastId());
        return Result.ok(new BookmarkState(command.podcastId(), false), REMOVED);
    }
}
