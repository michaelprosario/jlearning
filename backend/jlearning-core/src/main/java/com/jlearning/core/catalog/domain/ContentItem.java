package com.jlearning.core.catalog.domain;

import com.jlearning.core.shared.Entity;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * One podcast episode, imported from a content source. Identity is a GUID; {@code (sourceId,
 * externalId)} is the de-duplication key used by ingestion (ING-04). Items are never hard-deleted.
 */
public class ContentItem extends Entity {

    private final UUID sourceId;
    private final String externalId;
    private String title;
    private String description;
    private String descriptionText;
    private Instant contentDate;
    private Playback playback;
    private String originalUrl;
    private String thumbnailUrl;
    private Duration duration;
    private Set<String> tags;
    private ItemVisibility visibility;
    private final Set<OverridableField> adminOverrides;
    private String contentHash;
    private boolean needsEmbedding;
    private final Instant firstIngestedAt;
    private Instant lastIngestedAt;
    private Instant updatedAt;
    /** Concurrency token used by the persistence adapter for optimistic locking. Null until first saved. */
    private final Long version;

    /** Rebuilds an item from stored state. Use {@link #fromFeedEntry} for a new one. */
    public ContentItem(UUID id, UUID sourceId, String externalId, String title, String description,
                       String descriptionText, Instant contentDate, Playback playback, String originalUrl,
                       String thumbnailUrl, Duration duration, Set<String> tags, ItemVisibility visibility,
                       Set<OverridableField> adminOverrides, String contentHash, boolean needsEmbedding,
                       Instant firstIngestedAt, Instant lastIngestedAt, Instant updatedAt, Long version) {
        super(id);
        this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
        this.externalId = Objects.requireNonNull(externalId, "externalId");
        this.title = Objects.requireNonNull(title, "title");
        this.description = description;
        this.descriptionText = descriptionText;
        this.contentDate = Objects.requireNonNull(contentDate, "contentDate");
        this.playback = playback == null ? Playback.linkOnly() : playback;
        this.originalUrl = originalUrl;
        this.thumbnailUrl = thumbnailUrl;
        this.duration = duration;
        this.tags = tags == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(tags));
        this.visibility = visibility == null ? ItemVisibility.VISIBLE : visibility;
        this.adminOverrides = adminOverrides == null || adminOverrides.isEmpty()
                ? EnumSet.noneOf(OverridableField.class)
                : EnumSet.copyOf(adminOverrides);
        this.contentHash = contentHash;
        this.needsEmbedding = needsEmbedding;
        this.firstIngestedAt = Objects.requireNonNull(firstIngestedAt, "firstIngestedAt");
        this.lastIngestedAt = lastIngestedAt == null ? firstIngestedAt : lastIngestedAt;
        this.updatedAt = updatedAt == null ? firstIngestedAt : updatedAt;
        this.version = version;
    }

    /** A newly imported item. It is visible and waits for its embedding (ING-05). */
    public static ContentItem fromFeedEntry(UUID id, UUID sourceId, FeedEntry entry, Instant now) {
        Instant date = entry.publishedAt() == null ? now : entry.publishedAt();
        return new ContentItem(id, sourceId, entry.externalId(), entry.title(), entry.description(),
                entry.descriptionText(), date, entry.playback(), entry.originalUrl(), entry.thumbnailUrl(),
                entry.duration(), entry.tags(), ItemVisibility.VISIBLE, EnumSet.noneOf(OverridableField.class),
                entry.contentHash(), true, now, now, now, null);
    }

    /**
     * ING-04: applies a fresh copy of this item's feed entry. An unchanged entry is {@code SKIPPED}
     * and the item is left untouched, so it doesn't need saving. A changed entry updates every field
     * an admin hasn't overridden and flags the item for re-embedding. Visibility never changes.
     */
    public UpsertOutcome applyFeedEntry(FeedEntry entry, Instant now) {
        if (!entry.externalId().equals(externalId)) {
            throw new IllegalArgumentException("Entry " + entry.externalId() + " does not belong to item " + externalId);
        }
        String newHash = entry.contentHash();
        if (newHash.equals(contentHash)) {
            return UpsertOutcome.SKIPPED;
        }
        title = entry.title();
        description = entry.description();
        descriptionText = entry.descriptionText();
        if (entry.publishedAt() != null) {
            contentDate = entry.publishedAt();
        }
        playback = entry.playback();
        originalUrl = entry.originalUrl();
        thumbnailUrl = entry.thumbnailUrl();
        duration = entry.duration();
        if (!adminOverrides.contains(OverridableField.TAGS)) {
            tags = entry.tags();
        }
        contentHash = newHash;
        needsEmbedding = true;
        lastIngestedAt = now;
        updatedAt = now;
        return UpsertOutcome.UPDATED;
    }

    /** ADM-02: an admin sets the tags. Ingestion stops overwriting them. */
    public void overrideTags(Set<String> newTags, Instant now) {
        tags = FeedEntry.normalizeTags(newTags);
        adminOverrides.add(OverridableField.TAGS);
        needsEmbedding = true;
        updatedAt = now;
    }

    /** ADM-02 soft delete. Re-ingestion never brings a hidden item back. */
    public void hide(Instant now) {
        if (visibility != ItemVisibility.HIDDEN) {
            visibility = ItemVisibility.HIDDEN;
            updatedAt = now;
        }
    }

    public void unhide(Instant now) {
        if (visibility != ItemVisibility.VISIBLE) {
            visibility = ItemVisibility.VISIBLE;
            updatedAt = now;
        }
    }

    public MediaType getMediaType() {
        return playback.mediaType();
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getDescriptionText() {
        return descriptionText;
    }

    public Instant getContentDate() {
        return contentDate;
    }

    public Playback getPlayback() {
        return playback;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public Duration getDuration() {
        return duration;
    }

    public Set<String> getTags() {
        return tags;
    }

    public ItemVisibility getVisibility() {
        return visibility;
    }

    public Set<OverridableField> getAdminOverrides() {
        return Collections.unmodifiableSet(adminOverrides);
    }

    public String getContentHash() {
        return contentHash;
    }

    public boolean isNeedsEmbedding() {
        return needsEmbedding;
    }

    public Instant getFirstIngestedAt() {
        return firstIngestedAt;
    }

    public Instant getLastIngestedAt() {
        return lastIngestedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
