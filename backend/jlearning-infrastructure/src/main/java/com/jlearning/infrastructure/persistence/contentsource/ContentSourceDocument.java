package com.jlearning.infrastructure.persistence.contentsource;

import com.jlearning.core.catalog.domain.LastResult;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/** {@code content_sources} collection (see domainEntities.md, section 3). */
@Document(collection = ContentSourceDocument.COLLECTION)
public class ContentSourceDocument {

    public static final String COLLECTION = "content_sources";

    @Id
    private UUID id;
    private String name;
    private String nameLower;
    private String description;
    private SourceType type;
    private String feedLocator;
    private String resolvedFeedUrl;
    private SourceStatus status;
    private boolean ingestionEnabled;
    private Health health;
    private CacheHints cacheHints;
    private long itemCount;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;

    public static class Health {
        private Instant lastRunAt;
        private Instant lastSuccessAt;
        private LastResult lastResult;
        private String lastError;
        private int consecutiveFailures;

        public Instant getLastRunAt() { return lastRunAt; }
        public void setLastRunAt(Instant lastRunAt) { this.lastRunAt = lastRunAt; }
        public Instant getLastSuccessAt() { return lastSuccessAt; }
        public void setLastSuccessAt(Instant lastSuccessAt) { this.lastSuccessAt = lastSuccessAt; }
        public LastResult getLastResult() { return lastResult; }
        public void setLastResult(LastResult lastResult) { this.lastResult = lastResult; }
        public String getLastError() { return lastError; }
        public void setLastError(String lastError) { this.lastError = lastError; }
        public int getConsecutiveFailures() { return consecutiveFailures; }
        public void setConsecutiveFailures(int consecutiveFailures) { this.consecutiveFailures = consecutiveFailures; }
    }

    public static class CacheHints {
        private String etag;
        private String lastModified;

        public String getEtag() { return etag; }
        public void setEtag(String etag) { this.etag = etag; }
        public String getLastModified() { return lastModified; }
        public void setLastModified(String lastModified) { this.lastModified = lastModified; }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameLower() { return nameLower; }
    public void setNameLower(String nameLower) { this.nameLower = nameLower; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public SourceType getType() { return type; }
    public void setType(SourceType type) { this.type = type; }
    public String getFeedLocator() { return feedLocator; }
    public void setFeedLocator(String feedLocator) { this.feedLocator = feedLocator; }
    public String getResolvedFeedUrl() { return resolvedFeedUrl; }
    public void setResolvedFeedUrl(String resolvedFeedUrl) { this.resolvedFeedUrl = resolvedFeedUrl; }
    public SourceStatus getStatus() { return status; }
    public void setStatus(SourceStatus status) { this.status = status; }
    public boolean isIngestionEnabled() { return ingestionEnabled; }
    public void setIngestionEnabled(boolean ingestionEnabled) { this.ingestionEnabled = ingestionEnabled; }
    public Health getHealth() { return health; }
    public void setHealth(Health health) { this.health = health; }
    public CacheHints getCacheHints() { return cacheHints; }
    public void setCacheHints(CacheHints cacheHints) { this.cacheHints = cacheHints; }
    public long getItemCount() { return itemCount; }
    public void setItemCount(long itemCount) { this.itemCount = itemCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
