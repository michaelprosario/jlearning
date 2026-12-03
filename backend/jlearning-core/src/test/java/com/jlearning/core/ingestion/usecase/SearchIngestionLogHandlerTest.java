package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunContext;
import com.jlearning.core.ingestion.domain.RunScope;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.InMemoryIngestionLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SearchIngestionLogHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");
    private static final ContentSource SOURCE = ContentSource.create(UUID.randomUUID(), "SE Radio", null,
            SourceType.RSS, new FeedLocator("https://example.com/rss", "https://example.com/rss"), true, NOW);

    private InMemoryIngestionLogRepository log;
    private SearchIngestionLogHandler handler;

    @BeforeEach
    void setUp() {
        log = new InMemoryIngestionLogRepository();
        handler = new SearchIngestionLogHandler(log);
    }

    @Test
    void passesEveryFilterThroughAndMapsEntries() {
        RunContext run = new RunContext(UUID.randomUUID(), IngestionTrigger.MANUAL, RunScope.SINGLE_SOURCE);
        IngestionLogEntry failed = IngestionLogEntry.itemFailed(UUID.randomUUID(), run, SOURCE, null, "ep1",
                "Episode 1", FailureStage.SAVE, "Could not be saved: disk full", NOW);
        log.entries.add(failed);
        log.entries.add(IngestionLogEntry.added(UUID.randomUUID(), run, SOURCE, UUID.randomUUID(), "ep2", "Episode 2",
                NOW));

        Result<PageResult<IngestionLogEntryView>> result = handler.handle(new SearchIngestionLogQuery(run.runId(),
                SOURCE.getId(), Set.of(IngestionLogOutcome.ITEM_FAILED), IngestionTrigger.MANUAL,
                RunScope.SINGLE_SOURCE, NOW.minusSeconds(60), NOW.plusSeconds(60), 0, 10));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().items()).singleElement().isEqualTo(IngestionLogEntryView.from(failed));
        assertThat(log.lastFilter.runId()).isEqualTo(run.runId());
        assertThat(log.lastFilter.sourceId()).isEqualTo(SOURCE.getId());
        assertThat(log.lastFilter.trigger()).isEqualTo(IngestionTrigger.MANUAL);
        assertThat(log.lastFilter.runScope()).isEqualTo(RunScope.SINGLE_SOURCE);
        assertThat(log.lastPage).isEqualTo(new PageRequest(0, 10));
    }

    @Test
    void aMissingQueryReturnsTheFirstDefaultPage() {
        Result<PageResult<IngestionLogEntryView>> result = handler.handle(null);

        assertThat(result.isSuccess()).isTrue();
        assertThat(log.lastPage).isEqualTo(new PageRequest(0, PageRequest.DEFAULT_PAGE_SIZE));
        assertThat(log.lastFilter.outcomes()).isEmpty();
    }

    @Test
    void pageSizeIsCapped() {
        handler.handle(new SearchIngestionLogQuery(null, null, null, null, null, null, null, 2, 5000));

        assertThat(log.lastPage).isEqualTo(new PageRequest(2, PageRequest.MAX_PAGE_SIZE));
    }

    @Test
    void startMustNotBeAfterEnd() {
        Result<PageResult<IngestionLogEntryView>> result = handler.handle(new SearchIngestionLogQuery(null, null,
                null, null, null, NOW, NOW.minusSeconds(1), null, null));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getValidationErrors()).singleElement().satisfies(e -> assertThat(e.field()).isEqualTo("from"));
        assertThat(log.lastFilter).isNull();
    }

    @Test
    void anUnscopedRangeIsLimitedToAYear() {
        Instant from = NOW.minus(Duration.ofDays(400));

        assertThat(handler.handle(new SearchIngestionLogQuery(null, null, null, null, null, from, NOW, null, null))
                .getValidationErrors()).singleElement().satisfies(e -> assertThat(e.field()).isEqualTo("to"));
        assertThat(handler.handle(new SearchIngestionLogQuery(null, SOURCE.getId(), null, null, null, from, NOW,
                null, null)).isSuccess()).isTrue();
    }
}
