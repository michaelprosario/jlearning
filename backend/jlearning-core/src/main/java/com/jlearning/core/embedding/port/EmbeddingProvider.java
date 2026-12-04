package com.jlearning.core.embedding.port;

import java.util.List;

/**
 * Port to the embedding model (ING-05). Infrastructure runs {@code BAAI/bge-small-en-v1.5} in-process;
 * Core doesn't know which model it is. Documents and search queries are embedded differently, because
 * bge expects an instruction in front of short queries (docs/semanticSearch.md §8.1).
 */
public interface EmbeddingProvider {

    /** Embeddings are turned off: every embed call throws. */
    EmbeddingProvider DISABLED = new EmbeddingProvider() {
        @Override
        public boolean isEnabled() {
            return false;
        }

        @Override
        public String model() {
            return null;
        }

        @Override
        public int dimensions() {
            return 0;
        }

        @Override
        public List<float[]> embedDocuments(List<String> texts) {
            throw new IllegalStateException("Embeddings are turned off.");
        }

        @Override
        public float[] embedQuery(String query) {
            throw new IllegalStateException("Embeddings are turned off.");
        }
    };

    boolean isEnabled();

    /** Model name and revision, e.g. {@code BAAI/bge-small-en-v1.5@5c38ec7}. Null when disabled. */
    String model();

    int dimensions();

    /** One L2-normalised vector per text, in the same order. */
    List<float[]> embedDocuments(List<String> texts);

    /** An L2-normalised vector for a search query. */
    float[] embedQuery(String query);
}
