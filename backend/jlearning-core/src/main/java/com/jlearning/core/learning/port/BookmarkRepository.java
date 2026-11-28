package com.jlearning.core.learning.port;

import com.jlearning.core.learning.domain.Bookmark;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface BookmarkRepository {

    boolean exists(UUID userId, UUID contentItemId);

    /**
     * @throws com.jlearning.core.shared.UniqueConstraintViolationException when the learner already
     *         bookmarked this item (e.g. two clicks racing)
     */
    Bookmark save(Bookmark bookmark);

    /** Removes the learner's bookmark of this item. Returns false when there was none. */
    boolean delete(UUID userId, UUID contentItemId);

    /** Which of {@code contentItemIds} the learner has bookmarked. */
    Set<UUID> findBookmarkedItemIds(UUID userId, Collection<UUID> contentItemIds);

    /** Every item the learner has bookmarked, most recently bookmarked first (LRN-07). */
    List<UUID> findItemIdsNewestFirst(UUID userId);
}
