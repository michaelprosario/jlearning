package com.jlearning.core.embedding.domain;

/** Which content items an embedding pass checks (ADM-06). */
public enum EmbeddingScope {
    /** Items flagged {@code needsEmbedding}: new, changed, never embedded or failed last time. */
    PENDING,
    /** Every item, whatever its flag. Repairs missing records and backfills after a model change. */
    ALL
}
