package com.jlearning.core.ingestion.port;

import java.util.Optional;

/**
 * Port that makes sure only one ingestion run executes at a time, across every application instance
 * (ING-01). Infrastructure uses a distributed lock (ShedLock on MongoDB).
 */
public interface IngestionLock {

    /** The lock, or empty when another run holds it. Never waits. */
    Optional<Lease> tryAcquire();

    /** A held lock. Closing it releases the lock; closing twice is harmless. */
    interface Lease extends AutoCloseable {
        @Override
        void close();
    }
}
