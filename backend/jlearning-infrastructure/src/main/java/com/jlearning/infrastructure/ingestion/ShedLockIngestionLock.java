package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.ingestion.port.IngestionLock;
import com.jlearning.core.shared.port.Clock;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ING-01: one ingestion run at a time across every instance, using a ShedLock record in MongoDB.
 * If an instance dies mid-run, the lock expires after {@code jlearning.ingestion.lock-at-most-for}.
 */
@Component
public class ShedLockIngestionLock implements IngestionLock {

    public static final String LOCK_NAME = "content-ingestion";

    private final LockProvider provider;
    private final Duration lockAtMostFor;
    private final Clock clock;

    public ShedLockIngestionLock(LockProvider provider, IngestionProperties properties, Clock clock) {
        this.provider = provider;
        this.lockAtMostFor = properties.lockAtMostFor();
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
