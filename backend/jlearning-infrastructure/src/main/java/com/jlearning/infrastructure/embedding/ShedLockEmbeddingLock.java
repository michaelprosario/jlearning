package com.jlearning.infrastructure.embedding;

import com.jlearning.core.embedding.port.EmbeddingLock;
import com.jlearning.core.shared.port.Clock;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One embedding pass at a time across every instance (docs/semanticSearch.md §5.1), using the same
 * ShedLock collection as ingestion under its own name, so an admin populate and an ingestion run's
 * embedding phase don't embed the same items twice.
 */
public class ShedLockEmbeddingLock implements EmbeddingLock {

    public static final String LOCK_NAME = "content-embedding";

    private final LockProvider provider;
    private final Duration lockAtMostFor;
    private final Clock clock;

    public ShedLockEmbeddingLock(LockProvider provider, Duration lockAtMostFor, Clock clock) {
        this.provider = provider;
        this.lockAtMostFor = lockAtMostFor;
        this.clock = clock;
    }

    @Override
    public Optional<Lease> tryAcquire() {
        return provider.lock(new LockConfiguration(clock.now(), LOCK_NAME, lockAtMostFor, Duration.ZERO))
                .map(ShedLockLease::new);
    }

    private static final class ShedLockLease implements Lease {
        private final SimpleLock lock;
        private final AtomicBoolean released = new AtomicBoolean();

        private ShedLockLease(SimpleLock lock) {
            this.lock = lock;
        }

        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                lock.unlock();
            }
        }
    }
}
