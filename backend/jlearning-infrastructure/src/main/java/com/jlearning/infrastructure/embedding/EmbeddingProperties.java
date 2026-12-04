package com.jlearning.infrastructure.embedding;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Settings for content item embeddings (ING-05, ADM-06; docs/semanticSearch.md §8.4).
 *
 * @param enabled        false runs without a model: ingestion skips embedding and semantic search is unavailable
 * @param modelDir       directory holding {@code model.onnx} and {@code tokenizer.json} of bge-small-en-v1.5
 * @param modelName      stored on every embedding; a new revision is a new model, and items are re-embedded
 * @param batchSize      texts per model call
 * @param maxItemsPerRun most items an ingestion run's embedding phase checks
 * @param threads        ONNX Runtime intra-op threads; 0 means half the available processors
 * @param lockAtMostFor  how long the embedding lock is held if the process dies without releasing it
 * @param search         vector search settings
 */
@ConfigurationProperties(prefix = "jlearning.embedding")
public record EmbeddingProperties(Boolean enabled, Path modelDir, String modelName, Integer batchSize,
                                  Integer maxItemsPerRun, Integer threads, Duration lockAtMostFor, Search search) {

    public static final String DEFAULT_MODEL_NAME = "BAAI/bge-small-en-v1.5@5c38ec7";

    public EmbeddingProperties {
        enabled = enabled != null && enabled;
        modelDir = modelDir == null ? Path.of("/app/models/bge-small-en-v1.5") : modelDir;
        modelName = modelName == null || modelName.isBlank() ? DEFAULT_MODEL_NAME : modelName;
        batchSize = batchSize == null || batchSize < 1 ? 32 : batchSize;
        maxItemsPerRun = maxItemsPerRun == null || maxItemsPerRun < 1 ? 5000 : maxItemsPerRun;
        threads = threads == null || threads < 1 ? Math.max(1, Runtime.getRuntime().availableProcessors() / 2) : threads;
        lockAtMostFor = lockAtMostFor == null ? Duration.ofHours(2) : lockAtMostFor;
        search = search == null ? new Search(null, null) : search;
    }

    public enum SearchMode {
        /** MongoDB Atlas Vector Search ({@code $vectorSearch}); also works on the mongodb-atlas-local image. */
        ATLAS,
        /** Cosine similarity computed in Java over every vector; for plain MongoDB and small catalogues. */
        EXACT
    }

    public record Search(SearchMode mode, String indexName) {

        public static final String DEFAULT_INDEX = "vx_content_item_embeddings";

        public Search {
            mode = mode == null ? SearchMode.ATLAS : mode;
            indexName = indexName == null || indexName.isBlank() ? DEFAULT_INDEX : indexName;
        }
    }
}
