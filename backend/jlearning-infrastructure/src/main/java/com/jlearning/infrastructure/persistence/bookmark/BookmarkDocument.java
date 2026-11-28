package com.jlearning.infrastructure.persistence.bookmark;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/** {@code bookmarks} collection (see domainEntities.md, section 3). */
@Document(collection = BookmarkDocument.COLLECTION)
public class BookmarkDocument {

    public static final String COLLECTION = "bookmarks";

    @Id
    private UUID id;
    private UUID userId;
    private UUID contentItemId;
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getContentItemId() { return contentItemId; }
    public void setContentItemId(UUID contentItemId) { this.contentItemId = contentItemId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
