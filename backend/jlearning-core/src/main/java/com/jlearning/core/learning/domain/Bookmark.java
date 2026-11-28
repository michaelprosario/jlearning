package com.jlearning.core.learning.domain;

import com.jlearning.core.shared.Entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A learner's saved reference to a content item (LRN-06). Its own small aggregate, unique per
 * {@code (userId, contentItemId)}. It refers to the item by ID only, so re-ingesting the item
 * (which keeps the item's ID) never detaches it.
 */
public class Bookmark extends Entity {

    private final UUID userId;
    private final UUID contentItemId;
    private final Instant createdAt;

    public Bookmark(UUID id, UUID userId, UUID contentItemId, Instant createdAt) {
        super(id);
        this.userId = Objects.requireNonNull(userId, "userId");
        this.contentItemId = Objects.requireNonNull(contentItemId, "contentItemId");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static Bookmark create(UUID id, UUID userId, UUID contentItemId, Instant now) {
        return new Bookmark(id, userId, contentItemId, now);
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getContentItemId() {
        return contentItemId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
