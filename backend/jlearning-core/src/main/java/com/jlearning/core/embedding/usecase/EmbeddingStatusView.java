package com.jlearning.core.embedding.usecase;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.port.VectorSearch;

import java.time.Instant;

/**
 * ADM-06 status card.
 *
 * @param embeddedItems   items with an embedding by the configured model
 * @param pendingItems    items flagged as needing an embedding
 * @param populateRunning whether an embedding pass is running in this instance
 * @param lastPass        the last pass this instance finished, or null
 */
public record EmbeddingStatusView(boolean enabled, String model, int dimensions, long totalItems,
                                  long embeddedItems, long pendingItems, VectorSearch.VectorIndexStatus indexStatus,
                                  boolean populateRunning, EmbeddingRunResult lastPass, Instant lastPassFinishedAt) {
}
