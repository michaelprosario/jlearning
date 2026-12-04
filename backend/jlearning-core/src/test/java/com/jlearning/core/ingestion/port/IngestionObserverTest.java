package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionObserverTest {

    private final IngestionRun run = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.MANUAL, null, null, null,
            Instant.parse("2026-12-03T02:00:00Z"));

    @Test
    void compositeTellsEveryObserverEvenWhenOneThrows() {
        List<String> heard = new ArrayList<>();
        IngestionObserver first = new IngestionObserver() {
            @Override
            public void runFinished(IngestionRun r) {
                heard.add("first finished");
            }

            @Override
            public void runStarted(IngestionRun r, int count) {
                throw new IllegalStateException("boom");
            }
        };
        IngestionObserver second = new IngestionObserver() {
            @Override
            public void runFinished(IngestionRun r) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void runStarted(IngestionRun r, int count) {
                heard.add("second started " + count);
            }
        };

        IngestionObserver composite = IngestionObserver.composite(first, null, second);
        composite.runStarted(run, 3);
        composite.runFinished(run);

        assertThat(heard).containsExactly("second started 3", "first finished");
    }
}
