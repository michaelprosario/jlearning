package com.jlearning.core.support;

import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.shared.UniqueConstraintViolationException;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class InMemoryBookmarkRepository implements BookmarkRepository {

    public final Map<UUID, Bookmark> bookmarks = new LinkedHashMap<>();
    /** When set, the next save fails as if another request saved the same bookmark first. */
    public boolean raceOnNextSave;

    @Override
    public boolean exists(UUID userId, UUID contentItemId) {
        return bookmarks.values().stream().anyMatch(b -> matches(b, userId, contentItemId));
    }

    @Override
    public Bookmark save(Bookmark bookmark) {
        if (raceOnNextSave) {
            raceOnNextSave = false;
            bookmarks.put(UUID.randomUUID(), new Bookmark(UUID.randomUUID(), bookmark.getUserId(),
                    bookmark.getContentItemId(), bookmark.getCreatedAt()));
            throw new UniqueConstraintViolationException("contentItemId", null);
        }
        if (exists(bookmark.getUserId(), bookmark.getContentItemId())) {
            throw new UniqueConstraintViolationException("contentItemId", null);
        }
        bookmarks.put(bookmark.getId(), bookmark);
        return bookmark;
    }

    @Override
    public boolean delete(UUID userId, UUID contentItemId) {
        return bookmarks.values().removeIf(b -> matches(b, userId, contentItemId));
    }

    @Override
    public Set<UUID> findBookmarkedItemIds(UUID userId, Collection<UUID> contentItemIds) {
        return bookmarks.values().stream()
                .filter(b -> b.getUserId().equals(userId) && contentItemIds.contains(b.getContentItemId()))
                .map(Bookmark::getContentItemId)
                .collect(Collectors.toSet());
    }

    @Override
    public List<UUID> findItemIdsNewestFirst(UUID userId) {
        return bookmarks.values().stream()
                .filter(b -> b.getUserId().equals(userId))
                .sorted(Comparator.comparing(Bookmark::getCreatedAt).reversed())
                .map(Bookmark::getContentItemId)
                .toList();
    }

    public long countFor(UUID userId) {
        return bookmarks.values().stream().filter(b -> b.getUserId().equals(userId)).count();
    }

    private static boolean matches(Bookmark b, UUID userId, UUID contentItemId) {
        return b.getUserId().equals(userId) && b.getContentItemId().equals(contentItemId);
    }
}
