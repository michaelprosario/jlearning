package com.jlearning.core.ingestion.domain;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IngestionLogEntryTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");
    private static final RunContext RUN = new RunContext(UUID.randomUUID(), IngestionTrigger.MANUAL,
            RunScope.SINGLE_SOURCE);
    private static final ContentSource SOURCE = ContentSource.create(UUID.randomUUID(), "SE Radio", null,
            SourceType.RSS, new FeedLocator("https://example.com/rss", "https://example.com/rss"), true, NOW);

    @Test
    void factoriesCopyRunAndSourceContext() {
        UUID itemId = UUID.randomUUID();
        IngestionLogEntry e = IngestionLogEntry.added(UUID.randomUUID(), RUN, SOURCE, itemId, "ep1", "Episode 1", NOW);

        assertThat(e.runId()).isEqualTo(RUN.runId());
        assertThat(e.trigger()).isEqualTo(IngestionTrigger.MANUAL);
        assertThat(e.runScope()).isEqualTo(RunScope.SINGLE_SOURCE);
        assertThat(e.sourceId()).isEqualTo(SOURCE.getId());
        assertThat(e.sourceName()).isEqualTo("SE Radio");
        assertThat(e.contentItemId()).isEqualTo(itemId);
        assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.ADDED);
        assertThat(e.failureStage()).isNull();
        assertThat(e.reason()).isNull();
        assertThat(e.isFailure()).isFalse();
    }

    @Test
    void reasonIsOneLineAndTruncated() {
        String longReason = "line one\n\tline two " + "x".repeat(1000);

        IngestionLogEntry e = IngestionLogEntry.itemFailed(UUID.randomUUID(), RUN, SOURCE, null, null, null,
                FailureStage.PARSE, longReason, NOW);

        assertThat(e.reason()).startsWith("line one line two").hasSize(SourceRunResult.MAX_ERROR_LENGTH).endsWith("…");
        assertThat(e.isFailure()).isTrue();
    }

    @Test
    void aFailureAlwaysHasAReason() {
        IngestionLogEntry e = IngestionLogEntry.sourceFailed(UUID.randomUUID(), RUN, SOURCE, FailureStage.FETCH,
                null, NOW);

        assertThat(e.reason()).isEqualTo("Unknown error");
    }

    @Test
    void outcomeRulesAreEnforced() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> IngestionLogEntry.added(id, RUN, SOURCE, null, "ep1", "t", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IngestionLogEntry.itemFailed(id, RUN, SOURCE, null, "ep1", "t",
                FailureStage.FETCH, "r", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IngestionLogEntry.sourceFailed(id, RUN, SOURCE, FailureStage.SAVE, "r", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IngestionLogEntry(id, RUN.runId(), RUN.trigger(), RUN.runScope(),
                SOURCE.getId(), "s", UUID.randomUUID(), "ep1", "t", IngestionLogOutcome.UPDATED,
                FailureStage.SAVE, "r", NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void runContextScopeFollowsTheRun() {
        IngestionRun all = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.SCHEDULED, null, null, null, NOW);
        IngestionRun one = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.SOURCE_ADDED, null,
                SOURCE.getId(), "SE Radio", NOW);

        assertThat(RunContext.of(all).runScope()).isEqualTo(RunScope.ALL_SOURCES);
        assertThat(RunContext.of(one).runScope()).isEqualTo(RunScope.SINGLE_SOURCE);
        assertThat(RunContext.of(one).trigger()).isEqualTo(IngestionTrigger.SOURCE_ADDED);
    }
}
