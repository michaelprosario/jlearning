package com.jlearning.core.embedding.port;

import java.util.Optional;

/**
 * Port that keeps two embedding passes (an ingestion run's phase, an admin populate, the console) from
 * embedding the same items at once, across every instance. Infrastructure uses ShedLock.
 */
public interface EmbeddingLock {

    /** The lock, or empty when another pass holds it. Never waits. */
    Optional<Lease> tryAcquire();

    /** A held lock. Closing it releases the lock; closing twice is harmless. */
    interface Lease extends AutoCloseable {
        @Override
        void close();
    }
}
