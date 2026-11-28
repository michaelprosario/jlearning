package com.jlearning.core.ingestion.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IngestionRunTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");

    private static IngestionRun run() {
        return IngestionRun.start(UUID.randomUUID(), IngestionTrigger.SCHEDULED, null, null, null, NOW);
    }

    private static SourceRunResult ok(int added) {
        return new SourceRunResult(UUID.randomUUID(), "ok", SourceRunStatus.SUCCEEDED, added, 1, 2, 0, List.of(), 10);
    }

    private static SourceRunResult failed() {
        return SourceRunResult.failed(UUID.randomUUID(), "broken", "HTTP 404", 5);
    }

    @Test
    void succeedsWhenEverySourceSucceededOrWasNotModified() {
        IngestionRun run = run();
        run.addSourceResult(ok(2));
        run.addSourceResult(SourceRunResult.notModified(UUID.randomUUID(), "same", 3));

        run.complete(NOW.plusSeconds(60));

        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.getFinishedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void anEmptyRunSucceeds() {
        IngestionRun run = run();
        run.complete(NOW);
        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.getTotals()).isEqualTo(RunTotals.ZERO);
    }

    @Test
    void isPartiallyFailedWhenSomeSourcesFailed() {
        IngestionRun run = run();
        run.addSourceResult(ok(2));
        run.addSourceResult(failed());
        run.complete(NOW);

        assertThat(run.getStatus()).isEqualTo(RunStatus.PARTIALLY_FAILED);
        assertThat(run.getTotals()).isEqualTo(new RunTotals(2, 1, 2, 1, 2, 0));
    }

    @Test
    void failsWhenEverySourceFailed() {
        IngestionRun run = run();
        run.addSourceResult(failed());
        run.complete(NOW);
        assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
    }

    @Test
    void aFinishedRunCannotChange() {
        IngestionRun run = run();
        run.complete(NOW);

        assertThatThrownBy(() -> run.addSourceResult(ok(1))).isInstanceOf(IllegalStateException.class);
        run.abort("late", NOW);
        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.getFailureReason()).isNull();
    }

    @Test
    void abortKeepsResultsSoFar() {
        IngestionRun run = run();
        run.addSourceResult(ok(3));
        run.abort("boom", NOW);

        assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(run.getFailureReason()).isEqualTo("boom");
        assertThat(run.summary().totals().added()).isEqualTo(3);
    }

    @Test
    void errorsAreBoundedSoRunDocumentsStaySmall() {
        List<String> errors = java.util.stream.IntStream.range(0, 50).mapToObj(i -> "e" + i + " " + "x".repeat(900)).toList();
        SourceRunResult r = new SourceRunResult(UUID.randomUUID(), "s", SourceRunStatus.SUCCEEDED, 0, 0, 0, 50, errors, 1);

        assertThat(r.errors()).hasSize(SourceRunResult.MAX_ERRORS)
                .allSatisfy(e -> assertThat(e).hasSizeLessThanOrEqualTo(SourceRunResult.MAX_ERROR_LENGTH));
    }
}
