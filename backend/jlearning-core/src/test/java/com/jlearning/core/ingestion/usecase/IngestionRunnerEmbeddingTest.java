package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeEmbeddingLock;
import com.jlearning.core.support.FakeEmbeddingProvider;
import com.jlearning.core.support.FakeIngestionLock;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentItemEmbeddingRepository;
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

/** ING-05: the embedding phase at the end of every ingestion run (docs/semanticSearch.md §6). */
class IngestionRunnerEmbeddingTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");

    private InMemoryContentSourceRepository sources;
    private InMemoryContentItemRepository items;
    private InMemoryContentItemEmbeddingRepository embeddings;
    private InMemoryIngestionRunRepository runs;
    private InMemoryIngestionLogRepository log;
    private FakeEmbeddingProvider provider;
    private FakeEmbeddingLock embeddingLock;
    private StubFeedProvider feeds;
    private List<String> events;
    private IngestContentSourcesHandler handler;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        items = new InMemoryContentItemRepository();
        embeddings = new InMemoryContentItemEmbeddingRepository();
        runs = new InMemoryIngestionRunRepository();
        log = new InMemoryIngestionLogRepository();
        provider = new FakeEmbeddingProvider();
        embeddingLock = new FakeEmbeddingLock();
        feeds = new StubFeedProvider();
        events = new ArrayList<>();
        FixedClock clock = new FixedClock(NOW);
        SequentialIds ids = new SequentialIds();
        SourceIngester ingester = new SourceIngester(List.of(feeds), sources, items, ids, clock);
        ContentEmbedder embedder = new ContentEmbedder(items, embeddings, provider, embeddingLock, ids, clock,
                ContentEmbedder.Settings.DEFAULTS);
        IngestionObserver observer = new IngestionObserver() {
            @Override
            public void runFinished(IngestionRun run) {
                events.add("runFinished");
            }

            @Override
            public void sourceFinished(IngestionRun run, SourceRunResult r,
                                       int position, int total) {
                events.add("sourceFinished");
            }

            @Override
            public void embeddingStarted(IngestionRun run, long pendingCount) {
                events.add("embeddingStarted:" + pendingCount);
            }

            @Override
            public void embeddingFinished(IngestionRun run, EmbeddingRunResult result) {
                events.add("embeddingFinished:" + result.embedded());
            }
        };
        IngestionRunner runner = new IngestionRunner(sources, runs, new FakeIngestionLock(), ingester, observer, log,
                embedder, ids, clock);
        handler = new IngestContentSourcesHandler(runner);
    }

    private ContentSource source(String name) {
        return sources.save(ContentSource.create(UUID.randomUUID(), name, null, SourceType.RSS,
                new FeedLocator("https://example.com/" + name, "https://example.com/" + name), true, NOW));
    }

    private void feed(ContentSource source, String... titles) {
        List<FeedEntry> entries = new ArrayList<>();
        for (int i = 0; i < titles.length; i++) {
            entries.add(Entries.audio(source.getName() + "-" + i, titles[i]));
        }
        feeds.respond(source, new FeedFetchResult.Fetched(entries, List.of(), new HttpCacheHints("\"v1\"", null)));
    }

    private IngestionRunView run() {
        Result<IngestionRunView> result = handler.handle(IngestContentSourcesCommand.scheduled());
        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        return result.getValue();
    }

    @Test
    void embedsNewItemsAfterTheSourcesAndRecordsTheResultOnTheRun() {
        ContentSource java = source("java");
        feed(java, "Records", "Sealed classes");

        IngestionRunView run = run();

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.embedding()).isEqualTo(new EmbeddingRunResult(FakeEmbeddingProvider.MODEL, 2, 2, 0, 0, 0, null));
        assertThat(embeddings.embeddings).hasSize(2);
        assertThat(items.countNeedingEmbedding()).isZero();
        assertThat(events).containsExactly("sourceFinished", "embeddingStarted:2", "embeddingFinished:2",
                "runFinished");
        assertThat(runs.findById(run.id()).orElseThrow().getEmbedding()).isEqualTo(run.embedding());
    }

    @Test
    void aSecondRunDoesNotEmbedAgain() {
        ContentSource java = source("java");
        feed(java, "Records");
        run();

        IngestionRunView second = run();

        assertThat(second.embedding().checked()).isZero();
        assertThat(provider.documentsEmbedded()).isEqualTo(1);
    }

    @Test
    void embedsItemsLeftOverFromEarlierRunsToo() {
        ContentSource java = source("java");
        feed(java, "Records");
        provider.enabled = false;
        run();
        provider.enabled = true;
        feeds.respond(java, new FeedFetchResult.NotModified(new HttpCacheHints("\"v1\"", null)));

        IngestionRunView second = run();

        assertThat(second.embedding().embedded()).isEqualTo(1);
    }

    @Test
    void anEmbeddingFailureIsLoggedButDoesNotFailTheRun() {
        ContentSource java = source("java");
        feed(java, "Good", "Broken");
        provider.failingFragments.add("Broken");

        IngestionRunView run = run();

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.totals().failed()).as("source counts unchanged").isZero();
        assertThat(run.embedding().failed()).isEqualTo(1);
        IngestionLogEntry failure = log.entries.stream()
                .filter(e -> e.outcome() == IngestionLogOutcome.ITEM_FAILED).findFirst().orElseThrow();
        assertThat(failure.failureStage()).isEqualTo(FailureStage.EMBED);
        assertThat(failure.sourceId()).isEqualTo(java.getId());
        assertThat(failure.sourceName()).isEqualTo("java");
        assertThat(failure.itemTitle()).isEqualTo("Broken");
        assertThat(failure.runId()).isEqualTo(run.id());
        assertThat(failure.reason()).startsWith("Could not be embedded");
    }

    @Test
    void recordsDisabledWithoutCallingTheModel() {
        ContentSource java = source("java");
        feed(java, "Records");
        provider.enabled = false;

        IngestionRunView run = run();

        assertThat(run.embedding().skippedReason()).isEqualTo(EmbeddingSkipReason.DISABLED);
        assertThat(provider.documentCalls).isEmpty();
        assertThat(items.countNeedingEmbedding()).isEqualTo(1);
    }

    @Test
    void recordsLockHeldWhenAnAdminPopulateIsRunning() {
        ContentSource java = source("java");
        feed(java, "Records");
        embeddingLock.held = true;

        IngestionRunView run = run();

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.embedding().skippedReason()).isEqualTo(EmbeddingSkipReason.LOCK_HELD);
    }
}
