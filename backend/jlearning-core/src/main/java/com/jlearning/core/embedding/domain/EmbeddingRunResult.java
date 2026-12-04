package com.jlearning.core.embedding.domain;

/**
 * What one embedding pass did (ING-05, ADM-06). Recorded on the ingestion run whose embedding phase
 * it was; embedding failures never change the run's status.
 *
 * @param model           the model used; null when the pass was skipped because embeddings are disabled
 * @param checked         items looked at
 * @param embedded        items given a new embedding
 * @param alreadyEmbedded items that already had a current embedding, so the model wasn't called
 * @param failed          items that could not be embedded; they stay pending and are retried next time
 * @param skippedReason   set when the pass didn't run or stopped early
 */
public record EmbeddingRunResult(String model, int checked, int embedded, int alreadyEmbedded, int failed,
                                 long durationMs, EmbeddingSkipReason skippedReason) {

    public static EmbeddingRunResult skipped(String model, EmbeddingSkipReason reason) {
        return new EmbeddingRunResult(model, 0, 0, 0, 0, 0, reason);
    }
}
