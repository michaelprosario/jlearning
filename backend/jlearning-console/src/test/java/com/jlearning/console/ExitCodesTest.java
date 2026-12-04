package com.jlearning.console;

import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExitCodesTest {

    static IngestionRunView run(RunStatus status) {
        Instant at = Instant.parse("2026-12-03T02:00:00Z");
        return new IngestionRunView(UUID.randomUUID(), IngestionTrigger.SCHEDULED, null, null, null, status, at, at,
                RunTotals.ZERO, null, List.of(), true, null);
    }

    @Test
    void finishedRunsMapByStatus() {
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.SUCCEEDED)), false)).isEqualTo(0);
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.FAILED)), false)).isEqualTo(1);
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.PARTIALLY_FAILED)), false)).isEqualTo(3);
    }

    @Test
    void runsThatDidNotStartMapByErrorType() {
        assertThat(ExitCodes.of(Result.failure(ErrorType.CONFLICT, "Ingestion already running."), false)).isEqualTo(4);
        assertThat(ExitCodes.of(Result.notFound("Content source not found."), false)).isEqualTo(5);
        assertThat(ExitCodes.of(Result.invalid("sourceId", "paused"), false)).isEqualTo(5);
        assertThat(ExitCodes.of(Result.failure(ErrorType.UNEXPECTED, "boom"), false)).isEqualTo(1);
        assertThat(ExitCodes.of(null, false)).isEqualTo(1);
    }

    @Test
    void aCancelledRunIs130UnlessItFinishedAnyway() {
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.FAILED)), true)).isEqualTo(130);
        // The signal came after the last source: the run completed normally.
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.SUCCEEDED)), true)).isEqualTo(0);
        assertThat(ExitCodes.of(Result.ok(run(RunStatus.PARTIALLY_FAILED)), true)).isEqualTo(3);
    }

    @Test
    void everyCodeHasADescription() {
        for (int code : new int[]{0, 1, 2, 3, 4, 5, 130}) {
            assertThat(ExitCodes.describe(code)).isNotEqualTo("unknown");
        }
    }
}
