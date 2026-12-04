package com.jlearning.core.embedding.usecase;

import com.jlearning.core.embedding.domain.EmbeddingScope;

/** Returned when a populate has been started; it runs in the background. */
public record PopulateEmbeddingsStarted(EmbeddingScope scope, String model, long pendingItems) {
}
