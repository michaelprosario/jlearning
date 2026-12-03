package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeIngestionLock;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import com.jlearning.core.support.InMemoryIngestionLogRepository;
import com.jlearning.core.support.InMemoryIngestionRunRepository;
import com.jlearning.core.support.SequentialIds;
import com.jlearning.core.support.StubFeedProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** ADM-05: what ingestion writes to the ingestion log, for every trigger and scope. */
class IngestionLogTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");

    private InMemoryContentSourceRepository sources;
    private InMemoryContentItemRepository items;
    private InMemoryIngestionRunRepository runs;
    private InMemoryIngestionLogRepository log;
    private StubFeedProvider feeds;
    private RecordingObserver observer;
    private IngestionRunner runner;
    private List<Integer> runSavesAtEachAppend;

    private class RecordingObserver implements IngestionObserver {
        final List<IngestionLogEntry> produced = new ArrayList<>();
        final List<Integer> failedWrites = new ArrayList<>();

        @Override
        public void runFinished(IngestionRun run) {
        }

        @Override
        public void entriesProduced(List<IngestionLogEntry> entries) {
            produced.addAll(entries);
        }

        @Override
        public void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) {
            failedWrites.add(entryCount);
        }
    }

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        items = new InMemoryContentItemRepository();
        runs = new InMemoryIngestionRunRepository();
        runSavesAtEachAppend = new ArrayList<>();
        log = new InMemoryIngestionLogRepository() {
            @Override
            public void appendAll(List<IngestionLogEntry> batch) {
                runSavesAtEachAppend.add(runs.saveCount);
                super.appendAll(batch);
            }
        };
        feeds = new StubFeedProvider();
        observer = new RecordingObserver();
        runner = runnerWith(items);
    }

    private IngestionRunner runnerWith(InMemoryContentItemRepository itemRepository) {
        SequentialIds ids = new SequentialIds();
        FixedClock clock = new FixedClock(NOW);
        SourceIngester ingester = new SourceIngester(List.of(feeds), sources, itemRepository, ids, clock);
        return new IngestionRunner(sources, runs, new FakeIngestionLock(), ingester, observer, log, ids, clock);
    }

    private ContentSource source(String name) {
        return sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
    }

    private static FeedFetchResult fetched(FeedEntry... entries) {
        return new FeedFetchResult.Fetched(List.of(entries), List.of(), null);
    }

    private IngestionRunView run(IngestionTrigger trigger, UUID sourceId) {
        return new IngestContentSourcesHandler(runner)
                .handle(new IngestContentSourcesCommand(trigger, sourceId, null)).getValue();
    }

    private IngestionRunView runAll() {
        return run(IngestionTrigger.SCHEDULED, null);
    }

    @Test
    void addedItemsAreLoggedWithTheirItemAndRun() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")));

        IngestionRunView run = runAll();

        assertThat(log.entries).hasSize(2).allSatisfy(e -> {
            assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.ADDED);
            assertThat(e.runId()).isEqualTo(run.id());
            assertThat(e.trigger()).isEqualTo(IngestionTrigger.SCHEDULED);
            assertThat(e.runScope()).isEqualTo(RunScope.ALL_SOURCES);
            assertThat(e.sourceId()).isEqualTo(s.getId());
            assertThat(e.sourceName()).isEqualTo("a");
            assertThat(e.occurredAt()).isEqualTo(NOW);
        });
        ContentItem ep1 = items.forSource(s.getId()).stream()
                .filter(i -> i.getExternalId().equals("ep1")).findFirst().orElseThrow();
        assertThat(log.entries).filteredOn(e -> "ep1".equals(e.externalId())).singleElement()
                .satisfies(e -> {
                    assertThat(e.contentItemId()).isEqualTo(ep1.getId());
                    assertThat(e.itemTitle()).isEqualTo("Episode 1");
                });
    }

    @Test
    void changedItemsAreLoggedAsUpdatedAndUnchangedOnesAreNotLogged() {
        ContentSource s = source("a");
        FeedEntry ep1 = Entries.audio("ep1", "Episode 1");
        FeedEntry ep2 = Entries.audio("ep2", "Episode 2");
        feeds.respond(s, fetched(ep1, ep2));
        runAll();
        log.entries.clear();

        feeds.respond(s, fetched(Entries.withTitle(ep1, "Episode 1 (remastered)"), ep2, ep2));
        runAll();

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.UPDATED);
            assertThat(e.externalId()).isEqualTo("ep1");
            assertThat(e.itemTitle()).isEqualTo("Episode 1 (remastered)");
        });
    }

    @Test
    void unreadableEntriesAreLoggedWithTitleIdAndReason() {
        ContentSource s = source("a");
        feeds.respond(s, new FeedFetchResult.Fetched(List.of(),
                List.of(new FeedFetchResult.RejectedEntry("guid-9", "Bad episode", "it has no enclosure URL")), null));

        IngestionRunView run = runAll();

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.ITEM_FAILED);
            assertThat(e.failureStage()).isEqualTo(FailureStage.PARSE);
            assertThat(e.externalId()).isEqualTo("guid-9");
            assertThat(e.itemTitle()).isEqualTo("Bad episode");
            assertThat(e.contentItemId()).isNull();
            assertThat(e.reason()).isEqualTo("Entry \"Bad episode\" was skipped because it has no enclosure URL.");
        });
        // ADM-03 run detail text is unchanged.
        assertThat(run.sourceResults().get(0).errors())
                .containsExactly("Entry \"Bad episode\" was skipped because it has no enclosure URL.");
    }

    @Test
    void itemsThatCannotBeSavedAreLoggedWithTheReason() {
        ContentSource s = source("a");
        items.failingExternalIds.add("ep2");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")));

        runAll();

        assertThat(log.entries).extracting(IngestionLogEntry::outcome)
                .containsExactly(IngestionLogOutcome.ADDED, IngestionLogOutcome.ITEM_FAILED);
        assertThat(log.entries.get(1)).satisfies(e -> {
            assertThat(e.failureStage()).isEqualTo(FailureStage.SAVE);
            assertThat(e.externalId()).isEqualTo("ep2");
            assertThat(e.reason()).isEqualTo("Could not be saved: disk full");
        });
    }

    @Test
    void aConcurrentChangeIsLoggedAsASaveConflictOnTheExistingItem() {
        ContentSource s = source("a");
        FeedEntry ep1 = Entries.audio("ep1", "Episode 1");
        feeds.respond(s, fetched(ep1));
        runAll();
        UUID itemId = items.forSource(s.getId()).get(0).getId();
        log.entries.clear();
        InMemoryContentItemRepository conflicting = new InMemoryContentItemRepository() {
            @Override
            public ContentItem save(ContentItem item) {
                throw new StaleEntityException("version changed", null);
            }
        };
        conflicting.items.putAll(items.items);
        runner = runnerWith(conflicting);

        feeds.respond(s, fetched(Entries.withTitle(ep1, "Changed")));
        runAll();

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.failureStage()).isEqualTo(FailureStage.SAVE_CONFLICT);
            assertThat(e.contentItemId()).isEqualTo(itemId);
            assertThat(e.reason()).contains("another process");
        });
    }

    @Test
    void aFeedThatCannotBeReadIsLoggedOnceAsASourceFailure() {
        ContentSource s = source("a");
        feeds.respond(s, new FeedFetchResult.Failed("HTTP 500 fetching feed"));

        runAll();

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.SOURCE_FAILED);
            assertThat(e.failureStage()).isEqualTo(FailureStage.FETCH);
            assertThat(e.reason()).isEqualTo("HTTP 500 fetching feed");
            assertThat(e.externalId()).isNull();
        });
    }

    @Test
    void anUnexpectedErrorIsLoggedAsASourceFailure() {
        ContentSource s = source("a");
        SourceIngester exploding = new SourceIngester(List.of(), sources, items, new SequentialIds(),
                new FixedClock(NOW)) {
            @Override
            public SourceIngestion ingest(ContentSource source, com.jlearning.core.ingestion.domain.RunContext run) {
                throw new IllegalStateException("boom");
            }
        };
        runner = new IngestionRunner(sources, runs, new FakeIngestionLock(), exploding, observer, log,
                new SequentialIds(), new FixedClock(NOW));

        runAll();

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.outcome()).isEqualTo(IngestionLogOutcome.SOURCE_FAILED);
            assertThat(e.failureStage()).isEqualTo(FailureStage.UNEXPECTED);
            assertThat(e.reason()).isEqualTo("Unexpected error: boom");
            assertThat(e.sourceId()).isEqualTo(s.getId());
        });
    }

    @Test
    void notModifiedFeedsAreNotLogged() {
        ContentSource s = source("a");
        feeds.respond(s, new FeedFetchResult.NotModified(null));

        runAll();

        assertThat(log.entries).isEmpty();
        assertThat(log.batches).isEmpty();
    }

    @Test
    void entriesAreStoredInOneBatchPerSourceBeforeTheRunIsSaved() {
        ContentSource a = source("a");
        ContentSource b = source("b");
        feeds.respond(a, fetched(Entries.audio("a1", "A1"), Entries.audio("a2", "A2")));
        feeds.respond(b, fetched(Entries.audio("b1", "B1")));

        runAll();

        assertThat(log.batches).hasSize(2);
        assertThat(log.batches.get(0)).extracting(IngestionLogEntry::sourceId).containsOnly(a.getId());
        assertThat(log.batches.get(1)).extracting(IngestionLogEntry::sourceId).containsOnly(b.getId());
        // Saves: 1 at start, then one per source after its log entries were appended.
        assertThat(runSavesAtEachAppend).containsExactly(1, 2);
        assertThat(observer.produced).hasSize(3);
    }

    @Test
    void singleSourceRunsAreLoggedWithTheirTriggerAndScope() {
        ContentSource wanted = source("wanted");
        ContentSource other = source("other");
        feeds.respond(wanted, fetched(Entries.audio("ep1", "Episode 1")));
        feeds.respond(other, fetched(Entries.audio("ep2", "Episode 2")));

        run(IngestionTrigger.MANUAL, wanted.getId());
        run(IngestionTrigger.SOURCE_ADDED, wanted.getId());

        assertThat(log.entries).singleElement().satisfies(e -> {
            assertThat(e.trigger()).isEqualTo(IngestionTrigger.MANUAL);
            assertThat(e.runScope()).isEqualTo(RunScope.SINGLE_SOURCE);
            assertThat(e.sourceId()).isEqualTo(wanted.getId());
        });
    }

    @Test
    void aFailingLogWriteDoesNotChangeTheRun() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")));
        log.failWith = new IllegalStateException("mongo down");

        IngestionRunView run = runAll();

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.totals().added()).isEqualTo(2);
        assertThat(items.forSource(s.getId())).hasSize(2);
        assertThat(observer.failedWrites).containsExactly(2);
    }

    @Test
    void aBrokenObserverDoesNotStopTheLogBeingWritten() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1")));
        IngestionObserver broken = new IngestionObserver() {
            @Override
            public void runFinished(IngestionRun run) {
            }

            @Override
            public void entriesProduced(List<IngestionLogEntry> entries) {
                throw new IllegalStateException("logging down");
            }
        };
        SequentialIds ids = new SequentialIds();
        FixedClock clock = new FixedClock(NOW);
        runner = new IngestionRunner(sources, runs, new FakeIngestionLock(),
                new SourceIngester(List.of(feeds), sources, items, ids, clock), broken, log, ids, clock);

        assertThat(runAll().status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(log.entries).hasSize(1);
    }

    // Run detail (ADM-03 / ADM-05)

    @Test
    void runDetailSaysWhetherTheItemLogIsAvailable() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1")));
        IngestionRunView logged = runAll();
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1")));
        IngestionRunView quiet = runAll();   // nothing changed, so nothing logged
        IngestionRun running = runs.save(IngestionRun.start(UUID.randomUUID(), IngestionTrigger.MANUAL, null, null,
                null, NOW));
        GetIngestionRunDetailsHandler details = new GetIngestionRunDetailsHandler(runs, log);

        assertThat(details.handle(new GetIngestionRunDetailsQuery(logged.id())).getValue().itemLogAvailable()).isTrue();
        assertThat(details.handle(new GetIngestionRunDetailsQuery(quiet.id())).getValue().itemLogAvailable()).isFalse();
        assertThat(details.handle(new GetIngestionRunDetailsQuery(running.getId())).getValue().itemLogAvailable())
                .isTrue();
    }
}
