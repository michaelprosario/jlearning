package com.jlearning.core.embedding.domain;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.shared.Entity;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * The embedding of one content item by one model (ING-05, ADM-06). Linked to its item by
 * {@code contentItemId}; there is at most one per {@code (contentItemId, model)}. Kept apart from the
 * item so vectors don't weigh down item reads and embedding never conflicts with item edits
 * (docs/semanticSearch.md §4.1).
 */
public class ContentItemEmbedding extends Entity {

    private final UUID contentItemId;
    private final UUID sourceId;
    private final String model;
    private final int dimensions;
    private final String textHash;
    private final float[] vector;
    private final Instant embeddedAt;

    /** Rebuilds an embedding from stored state. Use {@link #create} for a new one. */
    public ContentItemEmbedding(UUID id, UUID contentItemId, UUID sourceId, String model, int dimensions,
                                String textHash, float[] vector, Instant embeddedAt) {
        super(id);
        this.contentItemId = Objects.requireNonNull(contentItemId, "contentItemId");
        this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
        this.model = requireText(model, "model");
        this.textHash = requireText(textHash, "textHash");
        this.embeddedAt = Objects.requireNonNull(embeddedAt, "embeddedAt");
        Objects.requireNonNull(vector, "vector");
        if (dimensions <= 0 || vector.length != dimensions) {
            throw new IllegalArgumentException("Expected a vector of " + dimensions + " numbers, got " + vector.length);
        }
        this.dimensions = dimensions;
        this.vector = vector.clone();
    }

    public static ContentItemEmbedding create(UUID id, ContentItem item, EmbeddingText text, String model,
                                              float[] vector, Instant now) {
        Objects.requireNonNull(vector, "vector");
        return new ContentItemEmbedding(id, item.getId(), item.getSourceId(), model, vector.length, text.hash(),
                vector, now);
    }

    /** True when this embedding was made by {@code model} from exactly this text, so it needn't be made again. */
    public boolean isCurrentFor(EmbeddingText text, String model) {
        return this.model.equals(model) && textHash.equals(text.hash());
    }

    public UUID getContentItemId() {
        return contentItemId;
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public String getModel() {
        return model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public String getTextHash() {
        return textHash;
    }

    public float[] getVector() {
        return vector.clone();
    }

    public Instant getEmbeddedAt() {
        return embeddedAt;
    }

    @Override
    public String toString() {
        return "ContentItemEmbedding[" + getId() + ", item " + contentItemId + ", " + model + ", "
                + Arrays.toString(Arrays.copyOf(vector, Math.min(3, vector.length))) + "...]";
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }
}
