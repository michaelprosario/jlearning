package com.jlearning.infrastructure.persistence.embedding;

import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * {@code content_item_embeddings} collection (docs/semanticSearch.md §5.2). The vector is stored as a
 * BSON array of doubles, which Atlas Vector Search indexes. {@code model} and {@code sourceId} are
 * the vector index's filter fields.
 */
@Document(collection = ContentItemEmbeddingDocument.COLLECTION)
public class ContentItemEmbeddingDocument {

    public static final String COLLECTION = "content_item_embeddings";

    @Id
    private UUID id;
    private UUID contentItemId;
    private UUID sourceId;
    private String model;
    private int dimensions;
    private String textHash;
    private List<Double> vector;
    private Instant embeddedAt;

    public static ContentItemEmbeddingDocument from(ContentItemEmbedding embedding) {
        ContentItemEmbeddingDocument d = new ContentItemEmbeddingDocument();
        d.id = embedding.getId();
        d.contentItemId = embedding.getContentItemId();
        d.sourceId = embedding.getSourceId();
        d.model = embedding.getModel();
        d.dimensions = embedding.getDimensions();
        d.textHash = embedding.getTextHash();
        d.vector = toList(embedding.getVector());
        d.embeddedAt = embedding.getEmbeddedAt();
        return d;
    }

    public ContentItemEmbedding toDomain() {
        return new ContentItemEmbedding(id, contentItemId, sourceId, model, dimensions, textHash, toArray(vector),
                embeddedAt);
    }

    public static List<Double> toList(float[] vector) {
        List<Double> list = new ArrayList<>(vector.length);
        for (float v : vector) {
            list.add((double) v);
        }
        return list;
    }

    public static float[] toArray(List<? extends Number> vector) {
        float[] array = new float[vector.size()];
        for (int i = 0; i < array.length; i++) {
            array[i] = vector.get(i).floatValue();
        }
        return array;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getContentItemId() { return contentItemId; }
    public void setContentItemId(UUID contentItemId) { this.contentItemId = contentItemId; }
    public UUID getSourceId() { return sourceId; }
    public void setSourceId(UUID sourceId) { this.sourceId = sourceId; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getDimensions() { return dimensions; }
    public void setDimensions(int dimensions) { this.dimensions = dimensions; }
    public String getTextHash() { return textHash; }
    public void setTextHash(String textHash) { this.textHash = textHash; }
    public List<Double> getVector() { return vector; }
    public void setVector(List<Double> vector) { this.vector = vector; }
    public Instant getEmbeddedAt() { return embeddedAt; }
    public void setEmbeddedAt(Instant embeddedAt) { this.embeddedAt = embeddedAt; }
}
