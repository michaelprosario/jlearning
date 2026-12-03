package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.catalog.domain.LastResult;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.shared.ErrorType;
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

class IngestionRunnerTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");

    private InMemoryContentSourceRepository sources;
    private InMemoryContentItemRepository items;
    private InMemoryIngestionRunRepository runs;
    private FakeIngestionLock lock;
    private StubFeedProvider feeds;
    private FixedClock clock;
    private List<IngestionRun> observed;
    private IngestContentSourcesHandler handler;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        items = new InMemoryContentItemRepository();
        runs = new InMemoryIngestionRunRepository();
        lock = new FakeIngestionLock();
        feeds = new StubFeedProvider();
        clock = new FixedClock(NOW);
        observed = new ArrayList<>();
        SequentialIds ids = new SequentialIds();
        SourceIngester ingester = new SourceIngester(List.of(feeds), sources, items, ids, clock);
        IngestionRunner runner = new IngestionRunner(sources, runs, lock, ingester, observed::add, ids, clock);
        handler = new IngestContentSourcesHandler(runner);
    }

    private ContentSource source(String name) {
        return sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
    }

    private static FeedFetchResult fetched(FeedEntry... entries) {
        return new FeedFetchResult.Fetched(List.of(entries), List.of(), new HttpCacheHints("\"v1\"", null));
    }

    private IngestionRunView runScheduled() {
        Result<IngestionRunView> result = handler.handle(IngestContentSourcesCommand.scheduled());
        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        return result.getValue();
    }

    private static SourceRunResult resultFor(IngestionRunView run, ContentSource source) {
        return run.sourceResults().stream().filter(r -> r.sourceId().equals(source.getId())).findFirst().orElseThrow();
    }

    // ING-01

    @Test
    void ingestsEveryActiveIngestionEnabledSourceAndSkipsTheRest() {
        ContentSource active = source("active");
        ContentSource paused = source("paused");
        paused.setIngestionEnabled(false, NOW);
        ContentSource inactive = source("inactive");
        inactive.deactivate(NOW);
        feeds.respond(active, fetched(Entries.audio("ep1", "Episode 1")));

        IngestionRunView run = runScheduled();

        assertThat(feeds.fetched).containsExactly(active);
        assertThat(run.trigger()).isEqualTo(IngestionTrigger.SCHEDULED);
        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.totals().sourcesProcessed()).isEqualTo(1);
        assertThat(run.totals().added()).isEqualTo(1);
        assertThat(runs.findById(run.id())).get().extracting(IngestionRun::getStatus).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(observed).hasSize(1);
        assertThat(lock.held).isFalse();
    }

    @Test
    void oneFailingSourceDoesNotStopTheOthers() {
        ContentSource broken = source("a-broken");
        ContentSource crashing = source("b-crashing");
        ContentSource good = source("c-good");
        feeds.respond(broken, new FeedFetchResult.Failed("HTTP 404 fetching feed"));
        feeds.crash(crashing, new IllegalStateException("parser exploded"));
        feeds.respond(good, fetched(Entries.audio("ep1", "Episode 1")));

        IngestionRunView run = runScheduled();

        assertThat(run.status()).isEqualTo(RunStatus.PARTIALLY_FAILED);
        assertThat(resultFor(run, broken).status()).isEqualTo(SourceRunStatus.FAILED);
        assertThat(resultFor(run, broken).errors()).containsExactly("HTTP 404 fetching feed");
        assertThat(resultFor(run, crashing).errors().get(0)).contains("parser exploded");
        assertThat(resultFor(run, good).added()).isEqualTo(1);
        assertThat(run.totals().sourcesFailed()).isEqualTo(2);
    }

    @Test
    void aRunWhereEverySourceFailsIsFailed() {
        source("broken");
        assertThat(runScheduled().status()).isEqualTo(RunStatus.FAILED);
    }

    @Test
    void onlyOneRunExecutesAtATime() {
        source("a");
        lock.held = true;

        Result<IngestionRunView> result = handler.handle(IngestContentSourcesCommand.scheduled());

        assertThat(result.getErrorType()).isEqualTo(ErrorType.CONFLICT);
        assertThat(result.getMessages()).containsExactly("Ingestion already running.");
        assertThat(runs.runs).isEmpty();
        assertThat(feeds.fetched).isEmpty();
    }

    @Test
    void progressIsSavedAfterEachSource() {
        source("a");
        source("b");

        runScheduled();

        // start + one per source + completion
        assertThat(runs.saveCount).isEqualTo(4);
    }

    @Test
    void runsLeftRunningByAStoppedProcessAreClosedWhenTheNextRunStarts() {
        IngestionRun orphan = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.MANUAL, null, null, null,
                NOW.minus(Duration.ofDays(1)));
        runs.save(orphan);

        runScheduled();

        assertThat(orphan.getStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(orphan.getFailureReason()).isEqualTo(IngestionRun.INTERRUPTED);
    }

    @Test
    void aSourceDeactivatedMidRunIsSkipped() {
        ContentSource first = source("a");
        ContentSource second = source("b");
        feeds.respond(first, fetched(Entries.audio("ep1", "Episode 1")));
        // The provider deactivates "b" while "a" is being fetched, as an admin might.
        StubFeedProvider deactivating = new StubFeedProvider() {
            @Override
            public FeedFetchResult fetch(ContentSource source) {
                second.deactivate(NOW);
                return feeds.fetch(source);
            }
        };
        SequentialIds ids = new SequentialIds();
        IngestionRunner runner = new IngestionRunner(sources, runs, lock,
                new SourceIngester(List.of(deactivating), sources, items, ids, clock), null, ids, clock);

        IngestionRunView run = new IngestContentSourcesHandler(runner).handle(IngestContentSourcesCommand.scheduled())
                .getValue();

        assertThat(run.sourceResults()).extracting(SourceRunResult::sourceId).containsExactly(first.getId());
    }

    // ADM-03 scope

    @Test
    void aRunCanBeScopedToOneSource() {
        ContentSource wanted = source("wanted");
        source("other");
        feeds.respond(wanted, fetched(Entries.audio("ep1", "Episode 1")));

        IngestionRunView run = handler.handle(
                new IngestContentSourcesCommand(IngestionTrigger.MANUAL, wanted.getId(), UUID.randomUUID())).getValue();

        assertThat(feeds.fetched).containsExactly(wanted);
        assertThat(run.scopeSourceId()).isEqualTo(wanted.getId());
        assertThat(run.scopeSourceName()).isEqualTo("wanted");
    }

    @Test
    void aScopedRunNeedsAnIngestibleSource() {
        ContentSource paused = source("paused");
        paused.setIngestionEnabled(false, NOW);
        ContentSource inactive = source("inactive");
        inactive.deactivate(NOW);

        assertThat(handler.handle(new IngestContentSourcesCommand(IngestionTrigger.MANUAL, paused.getId(), null))
                .getValidationErrors().get(0).message()).contains("paused");
        assertThat(handler.handle(new IngestContentSourcesCommand(IngestionTrigger.MANUAL, inactive.getId(), null))
                .getValidationErrors().get(0).message()).contains("inactive");
        assertThat(handler.handle(new IngestContentSourcesCommand(IngestionTrigger.MANUAL, UUID.randomUUID(), null))
                .getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(lock.acquisitions).isZero();
    }

    // ING-04

    @Test
    void runningTheSameIngestionTwiceAddsAndUpdatesNothingTheSecondTime() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")));

        IngestionRunView first = runScheduled();
        int savesAfterFirst = items.saveCount;
        IngestionRunView second = runScheduled();

        assertThat(first.totals().added()).isEqualTo(2);
        assertThat(second.totals().added()).isZero();
        assertThat(second.totals().updated()).isZero();
        assertThat(second.totals().skipped()).isEqualTo(2);
        assertThat(items.saveCount).isEqualTo(savesAfterFirst);
        assertThat(items.forSource(s.getId())).hasSize(2);
    }

    @Test
    void aChangedEntryUpdatesTheExistingItemInPlace() {
        ContentSource s = source("a");
        FeedEntry original = Entries.audio("ep1", "Episode 1");
        feeds.respond(s, fetched(original));
        runScheduled();
        UUID itemId = items.forSource(s.getId()).get(0).getId();

        feeds.respond(s, fetched(Entries.withTitle(original, "Episode 1 (remastered)")));
        IngestionRunView run = runScheduled();

        assertThat(run.totals().updated()).isEqualTo(1);
        assertThat(items.forSource(s.getId())).singleElement().satisfies(item -> {
            assertThat(item.getId()).isEqualTo(itemId);
            assertThat(item.getTitle()).isEqualTo("Episode 1 (remastered)");
            assertThat(item.isNeedsEmbedding()).isTrue();
        });
    }

    @Test
    void itemsThatDropOutOfTheFeedAreKept() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")));
        runScheduled();

        feeds.respond(s, fetched(Entries.audio("ep3", "Episode 3")));
        runScheduled();

        assertThat(items.forSource(s.getId())).extracting(ContentItem::getExternalId)
                .containsExactlyInAnyOrder("ep1", "ep2", "ep3");
        assertThat(sources.findById(s.getId()).orElseThrow().getItemCount()).isEqualTo(3);
    }

    @Test
    void hiddenItemsStayHidden() {
        ContentSource s = source("a");
        FeedEntry entry = Entries.audio("ep1", "Episode 1");
        feeds.respond(s, fetched(entry));
        runScheduled();
        items.forSource(s.getId()).get(0).hide(NOW);

        feeds.respond(s, fetched(Entries.withTitle(entry, "Changed")));
        runScheduled();

        assertThat(items.forSource(s.getId()).get(0).getVisibility()).isEqualTo(ItemVisibility.HIDDEN);
    }

    @Test
    void theSameExternalIdInTwoSourcesIsTwoItems() {
        ContentSource a = source("a");
        ContentSource b = source("b");
        feeds.respond(a, fetched(Entries.audio("ep1", "Episode 1")));
        feeds.respond(b, fetched(Entries.audio("ep1", "Episode 1")));

        assertThat(runScheduled().totals().added()).isEqualTo(2);
    }

    @Test
    void duplicateEntriesInOneFeedAreImportedOnce() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1"), Entries.audio("ep1", "Episode 1 again")));

        SourceRunResult r = resultFor(runScheduled(), s);

        assertThat(r.added()).isEqualTo(1);
        assertThat(r.skipped()).isEqualTo(1);
    }

    @Test
    void unreadableAndUnsavableEntriesAreCountedAsFailedWithoutFailingTheSource() {
        ContentSource s = source("a");
        items.failingExternalIds.add("ep2");
        feeds.respond(s, new FeedFetchResult.Fetched(
                List.of(Entries.audio("ep1", "Episode 1"), Entries.audio("ep2", "Episode 2")),
                List.of(new FeedFetchResult.RejectedEntry(null, null, "it has no ID, link or date")), null));

        SourceRunResult r = resultFor(runScheduled(), s);

        assertThat(r.status()).isEqualTo(SourceRunStatus.SUCCEEDED);
        assertThat(r.added()).isEqualTo(1);
        assertThat(r.failed()).isEqualTo(2);
        assertThat(r.errors()).hasSize(2).anySatisfy(e -> assertThat(e).contains("Episode 2").contains("disk full"));
    }

    // Source health (ADM-01 list, ADM-03 unhealthy flag)

    @Test
    void successRecordsHealthCacheHintsAndItemCount() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1")));

        runScheduled();

        ContentSource saved = sources.findById(s.getId()).orElseThrow();
        assertThat(saved.getHealth().lastResult()).isEqualTo(LastResult.SUCCEEDED);
        assertThat(saved.getHealth().lastRunAt()).isEqualTo(NOW);
        assertThat(saved.getCacheHints().etag()).isEqualTo("\"v1\"");
        assertThat(saved.getItemCount()).isEqualTo(1);
    }

    @Test
    void notModifiedFeedsAreRecordedAndKeepTheirHints() {
        ContentSource s = source("a");
        s.recordIngestionSuccess(LastResult.SUCCEEDED, new HttpCacheHints("\"v1\"", null), NOW);
        feeds.respond(s, new FeedFetchResult.NotModified(null));

        IngestionRunView run = runScheduled();

        assertThat(resultFor(run, s).status()).isEqualTo(SourceRunStatus.NOT_MODIFIED);
        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(s.getHealth().lastResult()).isEqualTo(LastResult.NOT_MODIFIED);
        assertThat(s.getCacheHints().etag()).isEqualTo("\"v1\"");
    }

    @Test
    void threeFailedRunsInARowMakeASourceUnhealthy() {
        ContentSource s = source("a");
        feeds.respond(s, new FeedFetchResult.Failed("HTTP 500"));

        runScheduled();
        runScheduled();
        assertThat(s.getHealth().isUnhealthy()).isFalse();
        runScheduled();

        assertThat(s.getHealth().isUnhealthy()).isTrue();
        assertThat(s.getHealth().lastError()).isEqualTo("HTTP 500");
    }

    @Test
    void anAdminEditDuringTheRunDoesNotLoseTheHealthUpdate() {
        ContentSource s = source("a");
        feeds.respond(s, fetched(Entries.audio("ep1", "Episode 1")));
        sources.staleSaves = 1;

        runScheduled();

        assertThat(sources.findById(s.getId()).orElseThrow().getHealth().lastResult()).isEqualTo(LastResult.SUCCEEDED);
    }

    @Test
    void aSourceWithNoProviderFails() {
        ContentSource s = source("a");
        SequentialIds ids = new SequentialIds();
        IngestionRunner runner = new IngestionRunner(sources, runs, lock,
                new SourceIngester(List.of(), sources, items, ids, clock), null, ids, clock);

        IngestionRunView run = new IngestContentSourcesHandler(runner).handle(IngestContentSourcesCommand.scheduled())
                .getValue();

        assertThat(resultFor(run, s).errors().get(0)).contains("No feed reader");
    }

    @Test
    void anUnexpectedErrorEndsTheRunAsFailedAndReleasesTheLock() {
        ContentSource s = source("a");
        InMemoryContentSourceRepository exploding = new InMemoryContentSourceRepository() {
            @Override
            public List<ContentSource> findIngestible() {
                throw new IllegalStateException("database unavailable");
            }
        };
        exploding.save(s);
        SequentialIds ids = new SequentialIds();
        IngestionRunner runner = new IngestionRunner(exploding, runs, lock,
                new SourceIngester(List.of(feeds), exploding, items, ids, clock), null, ids, clock);

        IngestionRunView run = new IngestContentSourcesHandler(runner).handle(IngestContentSourcesCommand.scheduled())
                .getValue();

        assertThat(run.status()).isEqualTo(RunStatus.FAILED);
        assertThat(run.failureReason()).contains("database unavailable");
        assertThat(lock.held).isFalse();
    }

    @Test
    void aBrokenObserverDoesNotAffectTheRun() {
        source("a");
        SequentialIds ids = new SequentialIds();
        IngestionRunner runner = new IngestionRunner(sources, runs, lock,
                new SourceIngester(List.of(feeds), sources, items, ids, clock), r -> {
                    throw new IllegalStateException("metrics down");
                }, ids, clock);

        Result<IngestionRunView> result = new IngestContentSourcesHandler(runner)
                .handle(IngestContentSourcesCommand.scheduled());

        assertThat(result.isSuccess()).isTrue();
        assertThat(lock.held).isFalse();
    }
}
