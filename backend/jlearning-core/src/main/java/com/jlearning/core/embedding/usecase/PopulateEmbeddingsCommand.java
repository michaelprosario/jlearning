package com.jlearning.core.embedding.usecase;

import com.jlearning.core.embedding.domain.EmbeddingScope;

/** ADM-06: embed content items in the background. A null scope means {@code PENDING}. */
public record PopulateEmbeddingsCommand(EmbeddingScope scope) {
}
