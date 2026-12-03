package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.port.CancellationSignal;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.shared.Result;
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
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/** Live progress callbacks and cooperative cancellation (console app, docs/ingestionConsoleApp.md §5). */
class IngestionRunnerProgressTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");

    private InMemoryContentSourceRepository sources;
    private InMemoryContentItemRepository items;
    private InMemoryIngestionRunRepository runs;
    private InMemoryIngestionLogRepository log;
    private FakeIngestionLock lock;
    private StubFeedProvider feeds;
    private FixedClock clock;
    private SequentialIds ids;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        items = new InMemoryContentItemRepository();
        runs = new InMemoryIngestionRunRepository();
        log = new InMemoryIngestionLogRepository();
        lock = new FakeIngestionLock();
        feeds = new StubFeedProvider();
        clock = new FixedClock(NOW);
        ids = new SequentialIds();
    }

    private IngestContentSourcesHandler handler(IngestionObserver observer) {
        return handler(observer, feeds);
    }

    private IngestContentSourcesHandler handler(IngestionObserver observer, StubFeedProvider provider) {
        SourceIngester ingester = new SourceIngester(List.of(provider), sources, items, ids, clock);
        return new IngestContentSourcesHandler(
                new IngestionRunner(sources, runs, lock, ingester, observer, log, ids, clock));
    }

    private ContentSource source(String name) {
        ContentSource s = sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
        feeds.respond(s, new FeedFetchResult.Fetched(List.of(Entries.audio(name + "-ep1", "Episode 1")), List.of(),
                new HttpCacheHints("\"v1\"", null)));
        return s;
    }

    /** Records each callback as one line. */
    static class Recorder implements IngestionObserver {
        final List<String> events = new ArrayList<>();

        @Override
        public void runFinished(IngestionRun run) {
            events.add("finished " + run.getStatus());
        }

        @Override
        public void runStarted(IngestionRun run, int sourceCount) {
            events.add("started " + sourceCount);
        }

        @Override
        public void sourceStarted(IngestionRun run, ContentSource source, int position, int total) {
            events.add("source " + position + "/" + total + " " + source.getName());
        }

        @Override
        public void sourceSkipped(IngestionRun run, UUID sourceId, int position, int total) {
            events.add("skipped " + position + "/" + total);
        }

        @Override
        public void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
            events.add("done " + position + "/" + total + " " + result.sourceName() + " " + result.status());
        }

        @Override
        public void entriesProduced(List<IngestionLogEntry> entries) {
            events.add("entries " + entries.size());
        }
    }

    @Test
    void reportsEachSourceInOrderWithItsPosition() {
        source("a");
        source("b");
        Recorder recorder = new Recorder();

        handler(recorder).handle(IngestContentSourcesCommand.scheduled());

        assertThat(recorder.events).containsExactly(
                "started 2",
                "source 1/2 a", "entries 1", "done 1/2 a SUCCEEDED",
                "source 2/2 b", "entries 1", "done 2/2 b SUCCEEDED",
                "finished SUCCEEDED");
    }

    @Test
    void aSourcePausedMidRunIsReportedAsSkipped() {
        ContentSource first = source("a");
        ContentSource second = source("b");
        StubFeedProvider pausing = new StubFeedProvider() {
            @Override
            public FeedFetchResult fetch(ContentSource source) {
                second.setIngestionEnabled(false, NOW);
                return feeds.fetch(source);
            }
        };
        Recorder recorder = new Recorder();

        handler(recorder, pausing).handle(IngestContentSourcesCommand.scheduled());

        assertThat(recorder.events).contains("done 1/2 " + first.getName() + " SUCCEEDED", "skipped 2/2");
    }

    @Test
    void anObserverThatThrowsInEveryCallbackChangesNothing() {
        source("a");
        IngestionObserver broken = new IngestionObserver() {
            @Override
            public void runFinished(IngestionRun run) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void runStarted(IngestionRun run, int sourceCount) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void sourceStarted(IngestionRun run, ContentSource source, int position, int total) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
                throw new IllegalStateException("boom");
            }
        };

        Result<IngestionRunView> result = handler(broken).handle(IngestContentSourcesCommand.scheduled());

        assertThat(result.getValue().status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(result.getValue().totals().added()).isEqualTo(1);
        assertThat(lock.held).isFalse();
    }

    @Test
    void cancellingStopsBetweenSourcesKeepsTheWorkDoneAndReleasesTheLock() {
        source("a");
        source("b");
        source("c");
        source("d");
        AtomicBoolean cancel = new AtomicBoolean();
        Recorder recorder = new Recorder() {
            @Override
            public void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
                super.sourceFinished(run, result, position, total);
                if (position == 2) {
                    cancel.set(true);
                }
            }
        };

        IngestionRunView run = handler(recorder)
                .handle(IngestContentSourcesCommand.scheduled(), cancel::get).getValue();

        assertThat(run.status()).isEqualTo(RunStatus.FAILED);
        assertThat(run.failureReason()).isEqualTo("Cancelled by operator after 2 of 4 sources.");
        assertThat(run.sourceResults()).hasSize(2);
        assertThat(run.totals().added()).isEqualTo(2);
        assertThat(feeds.fetched).hasSize(2);
        assertThat(log.entries).hasSize(2);
        assertThat(runs.findById(run.id())).get().extracting(IngestionRun::getStatus).isEqualTo(RunStatus.FAILED);
        assertThat(recorder.events).last().isEqualTo("finished FAILED");
        assertThat(lock.held).isFalse();
    }

    @Test
    void cancellingBeforeTheFirstSourceIngestsNothing() {
        source("a");

        IngestionRunView run = handler(null)
                .handle(IngestContentSourcesCommand.scheduled(), () -> true).getValue();

        assertThat(run.failureReason()).isEqualTo("Cancelled by operator after 0 of 1 sources.");
        assertThat(feeds.fetched).isEmpty();
        assertThat(lock.held).isFalse();
    }

    @Test
    void withoutASignalTheRunCompletesAsBefore() {
        source("a");

        IngestionRunView run = handler(null)
                .handle(IngestContentSourcesCommand.scheduled(), CancellationSignal.NONE).getValue();

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(handler(null).handle(IngestContentSourcesCommand.scheduled(), null).getValue().status())
                .isEqualTo(RunStatus.SUCCEEDED);
    }
}
