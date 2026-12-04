package com.jlearning.core.embedding.domain;

import com.jlearning.core.catalog.domain.ContentItem;

/** One content item that could not be embedded, and why. */
public record EmbeddingFailure(ContentItem item, String reason) {
}
