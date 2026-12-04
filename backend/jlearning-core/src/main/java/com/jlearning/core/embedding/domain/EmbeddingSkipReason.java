package com.jlearning.core.embedding.domain;

/** Why an embedding pass did not run, or stopped early. */
public enum EmbeddingSkipReason {
    /** Embeddings are turned off, or the model isn't loaded. */
    DISABLED,
    /** The run was cancelled before or during the pass. */
    CANCELLED,
    /** Another embedding pass (an admin populate, or another run) holds the embedding lock. */
    LOCK_HELD,
    /** The pass stopped on an unexpected error, e.g. the database was unreachable. */
    ERROR
}
