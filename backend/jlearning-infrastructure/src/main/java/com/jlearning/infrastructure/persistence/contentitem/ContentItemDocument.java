package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.OverridableField;
import com.jlearning.core.catalog.domain.PlaybackKind;
import com.jlearning.core.catalog.domain.SourceType;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@code content_items} collection (see domainEntities.md, section 3). {@code sourceName},
 * {@code sourceType} and {@code sourceActive} are copied from the item's source (DM-3) so learner
 * lists can filter and search without a {@code $lookup}; {@link ContentItemSourceFields} keeps them
 * in step. Embeddings live in their own collection, {@code content_item_embeddings} (ING-05).
 */
@Document(collection = ContentItemDocument.COLLECTION)
public class ContentItemDocument {

    public static final String COLLECTION = "content_items";

    @Id
    private UUID id;
    private UUID sourceId;
    private String externalId;
    private String sourceName;
    private SourceType sourceType;
    private boolean sourceActive;
    private String title;
    private String description;
    private String descriptionText;
    private Instant contentDate;
    /** Derived from playback; stored so list queries can filter on it. */
    private MediaType mediaType;
    private PlaybackDocument playback;
    private String originalUrl;
    private String thumbnailUrl;
    private Long durationSeconds;
    private List<String> tags;
    private ItemVisibility visibility;
    private List<OverridableField> adminOverrides;
    private String contentHash;
    private boolean needsEmbedding;
    private Instant firstIngestedAt;
    private Instant lastIngestedAt;
    private Instant updatedAt;
    @Version
    private Long version;

    public static class PlaybackDocument {
        private PlaybackKind kind;
        private String youtubeVideoId;
        private String embedUrl;
        private String enclosureUrl;
        private String mimeType;
        private Long lengthBytes;

        public PlaybackKind getKind() { return kind; }
        public void setKind(PlaybackKind kind) { this.kind = kind; }
        public String getYoutubeVideoId() { return youtubeVideoId; }
        public void setYoutubeVideoId(String youtubeVideoId) { this.youtubeVideoId = youtubeVideoId; }
        public String getEmbedUrl() { return embedUrl; }
        public void setEmbedUrl(String embedUrl) { this.embedUrl = embedUrl; }
        public String getEnclosureUrl() { return enclosureUrl; }
        public void setEnclosureUrl(String enclosureUrl) { this.enclosureUrl = enclosureUrl; }
        public String getMimeType() { return mimeType; }
        public void setMimeType(String mimeType) { this.mimeType = mimeType; }
        public Long getLengthBytes() { return lengthBytes; }
        public void setLengthBytes(Long lengthBytes) { this.lengthBytes = lengthBytes; }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSourceId() { return sourceId; }
    public void setSourceId(UUID sourceId) { this.sourceId = sourceId; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }
    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }
    public boolean isSourceActive() { return sourceActive; }
    public void setSourceActive(boolean sourceActive) { this.sourceActive = sourceActive; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getDescriptionText() { return descriptionText; }
    public void setDescriptionText(String descriptionText) { this.descriptionText = descriptionText; }
    public Instant getContentDate() { return contentDate; }
    public void setContentDate(Instant contentDate) { this.contentDate = contentDate; }
    public MediaType getMediaType() { return mediaType; }
    public void setMediaType(MediaType mediaType) { this.mediaType = mediaType; }
    public PlaybackDocument getPlayback() { return playback; }
    public void setPlayback(PlaybackDocument playback) { this.playback = playback; }
    public String getOriginalUrl() { return originalUrl; }
    public void setOriginalUrl(String originalUrl) { this.originalUrl = originalUrl; }
    public String getThumbnailUrl() { return thumbnailUrl; }
    public void setThumbnailUrl(String thumbnailUrl) { this.thumbnailUrl = thumbnailUrl; }
    public Long getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Long durationSeconds) { this.durationSeconds = durationSeconds; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public ItemVisibility getVisibility() { return visibility; }
    public void setVisibility(ItemVisibility visibility) { this.visibility = visibility; }
    public List<OverridableField> getAdminOverrides() { return adminOverrides; }
    public void setAdminOverrides(List<OverridableField> adminOverrides) { this.adminOverrides = adminOverrides; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public boolean isNeedsEmbedding() { return needsEmbedding; }
    public void setNeedsEmbedding(boolean needsEmbedding) { this.needsEmbedding = needsEmbedding; }
    public Instant getFirstIngestedAt() { return firstIngestedAt; }
    public void setFirstIngestedAt(Instant firstIngestedAt) { this.firstIngestedAt = firstIngestedAt; }
    public Instant getLastIngestedAt() { return lastIngestedAt; }
    public void setLastIngestedAt(Instant lastIngestedAt) { this.lastIngestedAt = lastIngestedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
