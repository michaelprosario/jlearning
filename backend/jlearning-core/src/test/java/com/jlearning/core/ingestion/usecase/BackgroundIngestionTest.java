package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.NewSourceIngestion;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeIngestionLock;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import com.jlearning.core.support.InMemoryIngestionRunRepository;
import com.jlearning.core.support.SequentialIds;
import com.jlearning.core.support.StubFeedProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** ADM-03: run now, run history and run detail. */
class BackgroundIngestionTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final UUID ADMIN = UUID.randomUUID();

    private InMemoryContentSourceRepository sources;
    private InMemoryIngestionRunRepository runs;
    private FakeIngestionLock lock;
    private StubFeedProvider feeds;
    private FixedClock clock;
    private IngestionRunner runner;
    /** Background work waits here until the test runs it. */
    private final List<Runnable> queued = new ArrayList<>();
    private BackgroundIngestion background;
    private TriggerIngestionHandler trigger;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        runs = new InMemoryIngestionRunRepository();
        lock = new FakeIngestionLock();
        feeds = new StubFeedProvider();
        clock = new FixedClock(NOW);
        SequentialIds ids = new SequentialIds();
        runner = new IngestionRunner(sources, runs, lock,
                new SourceIngester(List.of(feeds), sources, new InMemoryContentItemRepository(), ids, clock),
                null, ids, clock);
        background = new BackgroundIngestion(runner, queued::add);
        trigger = new TriggerIngestionHandler(background);
    }

    private ContentSource source(String name) {
        ContentSource s = sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
        feeds.respond(s, new FeedFetchResult.Fetched(List.of(Entries.audio("ep-" + name, "Episode")), List.of(), null));
        return s;
    }

    private void runQueued() {
        List<Runnable> work = new ArrayList<>(queued);
        queued.clear();
        work.forEach(Runnable::run);
    }

    @Test
    void runNowReturnsTheRunningRunAndDoesTheWorkInTheBackground() {
        source("a");

        Result<IngestionRunView> result = trigger.handle(new TriggerIngestionCommand(null, ADMIN));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessages()).containsExactly("Ingestion started for all active sources.");
        IngestionRunView view = result.getValue();
        assertThat(view.status()).isEqualTo(RunStatus.RUNNING);
        assertThat(view.trigger()).isEqualTo(IngestionTrigger.MANUAL);
        assertThat(view.triggeredBy()).isEqualTo(ADMIN);
        assertThat(feeds.fetched).isEmpty();

        runQueued();

        assertThat(runs.findById(view.id()).orElseThrow().getStatus()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(feeds.fetched).hasSize(1);
        assertThat(lock.held).isFalse();
    }

    @Test
    void aSecondRunNowWhileOneIsInProgressIsRejected() {
        source("a");
        trigger.handle(new TriggerIngestionCommand(null, ADMIN));

        Result<IngestionRunView> second = trigger.handle(new TriggerIngestionCommand(null, ADMIN));

        assertThat(second.getErrorType()).isEqualTo(ErrorType.CONFLICT);
        assertThat(second.getMessages()).containsExactly("Ingestion already running.");
        assertThat(runs.runs).hasSize(1);
    }

    @Test
    void runNowForOneSourceNamesItInTheMessage() {
        ContentSource s = source("SE Radio");

        Result<IngestionRunView> result = trigger.handle(new TriggerIngestionCommand(s.getId(), ADMIN));

        assertThat(result.getMessages()).containsExactly("Ingestion started for SE Radio.");
        assertThat(result.getValue().scopeSourceId()).isEqualTo(s.getId());
    }

    @Test
    void ifTheWorkCannotBeQueuedTheRunFailsAndTheLockIsReleased() {
        source("a");
        BackgroundIngestion refusing = new BackgroundIngestion(runner, task -> {
            throw new IllegalStateException("executor shut down");
        });

        Result<IngestionRunView> result = new TriggerIngestionHandler(refusing)
                .handle(new TriggerIngestionCommand(null, ADMIN));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.UNEXPECTED);
        assertThat(lock.held).isFalse();
        assertThat(runs.runs.values()).singleElement().satisfies(run -> {
            assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
            assertThat(run.getFailureReason()).contains("executor shut down");
        });
    }

    @Test
    void aNewSourceGetsItsFirstIngestion() {
        ContentSource s = source("new");

        assertThat(background.requestFirstIngestion(s.getId())).isEqualTo(NewSourceIngestion.Outcome.STARTED);
        runQueued();

        IngestionRun run = runs.runs.values().iterator().next();
        assertThat(run.getTrigger()).isEqualTo(IngestionTrigger.SOURCE_ADDED);
        assertThat(run.getScopeSourceId()).isEqualTo(s.getId());
        assertThat(run.getTotals().added()).isEqualTo(1);
    }

    @Test
    void aNewSourceAddedDuringARunIsReportedAsAlreadyRunning() {
        source("a");
        trigger.handle(new TriggerIngestionCommand(null, ADMIN));
        ContentSource s = source("new");

        assertThat(background.requestFirstIngestion(s.getId())).isEqualTo(NewSourceIngestion.Outcome.ALREADY_RUNNING);
    }

    @Test
    void runHistoryIsNewestFirstAndPaged() {
        source("a");
        for (int i = 0; i < 3; i++) {
            trigger.handle(new TriggerIngestionCommand(null, ADMIN));
            runQueued();
            clock.advance(Duration.ofHours(1));
        }
        GetIngestionRunsHandler history = new GetIngestionRunsHandler(runs);

        PageResult<IngestionRunSummary> page = history.handle(new GetIngestionRunsQuery(0, 2)).getValue();

        assertThat(page.totalItems()).isEqualTo(3);
        assertThat(page.items()).hasSize(2);
        assertThat(page.items().get(0).startedAt()).isAfter(page.items().get(1).startedAt());
        assertThat(page.items().get(0).totals().sourcesProcessed()).isEqualTo(1);
        assertThat(history.handle(null).getValue().pageSize()).isEqualTo(20);
    }

    @Test
    void runDetailShowsPerSourceResults() {
        ContentSource s = source("a");
        UUID runId = trigger.handle(new TriggerIngestionCommand(null, ADMIN)).getValue().id();
        runQueued();
        GetIngestionRunDetailsHandler details = new GetIngestionRunDetailsHandler(runs);

        IngestionRunView view = details.handle(new GetIngestionRunDetailsQuery(runId)).getValue();

        assertThat(view.sourceResults()).singleElement().satisfies(r -> {
            assertThat(r.sourceId()).isEqualTo(s.getId());
            assertThat(r.added()).isEqualTo(1);
        });
        assertThat(details.handle(new GetIngestionRunDetailsQuery(UUID.randomUUID())).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
        assertThat(details.handle(new GetIngestionRunDetailsQuery(null)).getErrorType())
                .isEqualTo(ErrorType.VALIDATION);
    }
}
