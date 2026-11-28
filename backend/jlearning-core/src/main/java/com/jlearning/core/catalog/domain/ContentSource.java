package com.jlearning.core.catalog.domain;

import com.jlearning.core.shared.Entity;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** A curated publisher of podcasts (YouTube channel or playlist, RSS feed or Atom feed). */
public class ContentSource extends Entity {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    private String name;
    private String description;
    private SourceType type;
    private FeedLocator feedLocator;
    private SourceStatus status;
    private boolean ingestionEnabled;
    private IngestionHealth health;
    private HttpCacheHints cacheHints;
    private long itemCount;
    private final Instant createdAt;
    private Instant updatedAt;
    /** Concurrency token used by the persistence adapter for optimistic locking. Null until first saved. */
    private final Long version;

    /** Rebuilds a source from stored state. Use {@link #create} for a new one. */
    public ContentSource(UUID id, String name, String description, SourceType type, FeedLocator feedLocator,
                         SourceStatus status, boolean ingestionEnabled, IngestionHealth health,
                         HttpCacheHints cacheHints, long itemCount, Instant createdAt, Instant updatedAt,
                         Long version) {
        super(id);
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.type = Objects.requireNonNull(type, "type");
        this.feedLocator = Objects.requireNonNull(feedLocator, "feedLocator");
        this.status = status == null ? SourceStatus.ACTIVE : status;
        this.ingestionEnabled = ingestionEnabled;
        this.health = health == null ? IngestionHealth.neverRun() : health;
        this.cacheHints = cacheHints == null ? HttpCacheHints.none() : cacheHints;
        this.itemCount = itemCount;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = updatedAt == null ? createdAt : updatedAt;
        this.version = version;
    }

    public static ContentSource create(UUID id, String name, String description, SourceType type,
                                       FeedLocator feedLocator, boolean ingestionEnabled, Instant now) {
        return new ContentSource(id, name.trim(), normalizeDescription(description), type, feedLocator,
                SourceStatus.ACTIVE, ingestionEnabled, IngestionHealth.neverRun(), HttpCacheHints.none(),
                0, now, now, null);
    }

    /** Name used for case-insensitive uniqueness. */
    public static String nameKey(String name) {
        return name == null ? null : name.trim().toLowerCase(Locale.ROOT);
    }

    public void updateDetails(String newName, String newDescription, Instant now) {
        this.name = Objects.requireNonNull(newName, "name").trim();
        this.description = normalizeDescription(newDescription);
        this.updatedAt = now;
    }

    /** Points the source at a different feed. Cached HTTP hints belong to the old feed, so they are cleared. */
    public void changeFeed(SourceType newType, FeedLocator newLocator, Instant now) {
        boolean changed = newType != type || !newLocator.equals(feedLocator);
        this.type = Objects.requireNonNull(newType, "type");
        this.feedLocator = Objects.requireNonNull(newLocator, "feedLocator");
        if (changed) {
            this.cacheHints = HttpCacheHints.none();
        }
        this.updatedAt = now;
    }

    /** Soft delete: hides the source and its podcasts from learners and skips it during ingestion. */
    public void deactivate(Instant now) {
        if (status != SourceStatus.INACTIVE) {
            status = SourceStatus.INACTIVE;
            updatedAt = now;
        }
    }

    public void reactivate(Instant now) {
        if (status != SourceStatus.ACTIVE) {
            status = SourceStatus.ACTIVE;
            updatedAt = now;
        }
    }

    /** Pauses or resumes importing without hiding content the source already has. */
    public void setIngestionEnabled(boolean enabled, Instant now) {
        if (ingestionEnabled != enabled) {
            ingestionEnabled = enabled;
            updatedAt = now;
        }
    }

    public void recordIngestionSuccess(LastResult result, HttpCacheHints newHints, Instant now) {
        health = health.recordSuccess(now, result);
        if (newHints != null) {
            cacheHints = newHints;
        }
        updatedAt = now;
    }

    public void recordIngestionFailure(String error, Instant now) {
        health = health.recordFailure(now, error);
        updatedAt = now;
    }

    /** The number of items imported from this source, shown in the admin list (ADM-01). */
    public void recordItemCount(long count) {
        itemCount = Math.max(0, count);
    }

    public boolean isActive() {
        return status == SourceStatus.ACTIVE;
    }

    public boolean isIngestible() {
        return isActive() && ingestionEnabled;
    }

    public String getNameKey() {
        return nameKey(name);
    }

    private static String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public SourceType getType() {
        return type;
    }

    public FeedLocator getFeedLocator() {
        return feedLocator;
    }

    public SourceStatus getStatus() {
        return status;
    }

    public boolean isIngestionEnabled() {
        return ingestionEnabled;
    }

    public IngestionHealth getHealth() {
        return health;
    }

    public HttpCacheHints getCacheHints() {
        return cacheHints;
    }

    public long getItemCount() {
        return itemCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
