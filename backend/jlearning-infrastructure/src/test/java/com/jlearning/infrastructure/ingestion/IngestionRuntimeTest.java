package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.port.IngestionLock;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionRuntimeTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");

    @Test
    void theLockUsesOneNameWithAnExpiryAndReleasesOnce() {
        AtomicReference<LockConfiguration> requested = new AtomicReference<>();
        AtomicInteger unlocks = new AtomicInteger();
        LockProvider provider = config -> {
            requested.set(config);
            SimpleLock lock = unlocks::incrementAndGet;
            return Optional.of(lock);
        };
        ShedLockIngestionLock lock = new ShedLockIngestionLock(provider, IngestionProperties.defaults(), () -> NOW);

        IngestionLock.Lease lease = lock.tryAcquire().orElseThrow();
        lease.close();
        lease.close();

        assertThat(requested.get().getName()).isEqualTo(ShedLockIngestionLock.LOCK_NAME);
        assertThat(requested.get().getLockAtMostUntil()).isEqualTo(NOW.plus(Duration.ofHours(2)));
        assertThat(unlocks).hasValue(1);
    }

    @Test
    void aHeldLockIsReportedAsUnavailable() {
        ShedLockIngestionLock lock = new ShedLockIngestionLock(config -> Optional.empty(),
                IngestionProperties.defaults(), () -> NOW);
        assertThat(lock.tryAcquire()).isEmpty();
    }

    @Test
    void finishedRunsAreRecordedAsMetrics() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        IngestionRun run = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.SCHEDULED, null, null, null, NOW);
        run.addSourceResult(new SourceRunResult(UUID.randomUUID(), "Good", SourceRunStatus.SUCCEEDED, 3, 1, 5, 0,
                List.of(), 100));
        run.addSourceResult(SourceRunResult.failed(UUID.randomUUID(), "Broken", "HTTP 404", 10));
        run.complete(NOW.plusSeconds(90));

        new MetricsIngestionObserver(registry).runFinished(run);

        assertThat(registry.get("jlearning.ingestion.run.duration").tag("status", "PARTIALLY_FAILED").timer()
                .totalTime(java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(90.0);
        assertThat(registry.get("jlearning.ingestion.items").tag("outcome", "added").counter().count()).isEqualTo(3.0);
        assertThat(registry.get("jlearning.ingestion.source.failures").tag("source", "Broken").counter().count())
                .isEqualTo(1.0);
    }
}
