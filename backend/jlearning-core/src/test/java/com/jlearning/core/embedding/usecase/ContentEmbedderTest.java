package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import com.jlearning.core.embedding.domain.EmbeddingFailure;
import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingScope;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.embedding.domain.EmbeddingText;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeEmbeddingLock;
import com.jlearning.core.support.FakeEmbeddingProvider;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentItemEmbeddingRepository;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.SequentialIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.jlearning.core.support.FakeEmbeddingProvider.MODEL;
import static org.assertj.core.api.Assertions.assertThat;

class ContentEmbedderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");
    private static final UUID SOURCE = UUID.randomUUID();

    private InMemoryContentItemRepository items;
    private InMemoryContentItemEmbeddingRepository embeddings;
    private FakeEmbeddingProvider provider;
    private FakeEmbeddingLock lock;
    private SequentialIds ids;
    private List<EmbeddingFailure> failures;
    private ContentEmbedder embedder;

    @BeforeEach
    void setUp() {
        items = new InMemoryContentItemRepository();
        embeddings = new InMemoryContentItemEmbeddingRepository();
        provider = new FakeEmbeddingProvider();
        lock = new FakeEmbeddingLock();
        ids = new SequentialIds();
        failures = new ArrayList<>();
        embedder = embedder(new ContentEmbedder.Settings(32, 5000));
    }

    private ContentEmbedder embedder(ContentEmbedder.Settings settings) {
        return new ContentEmbedder(items, embeddings, provider, lock, ids, new FixedClock(NOW), settings);
    }

    private ContentItem item(String externalId, String title) {
        ContentItem item = ContentItem.fromFeedEntry(new UUID(1L, items.items.size() + 1L), SOURCE,
                Entries.audio(externalId, title), NOW);
        items.save(item);
        return item;
    }

    private EmbeddingRunResult embedPending() {
        return embedder.embedPending(null, new ContentEmbedder.Listener() {
            @Override
            public void itemFailed(EmbeddingFailure failure) {
                failures.add(failure);
            }
        });
    }

    private EmbeddingRunResult embedAll() {
        return embedder.execute(embedder.start().getValue(), EmbeddingScope.ALL, Integer.MAX_VALUE, null, null);
    }

    @Test
    void embedsPendingItemsFromTitlePipeDescriptionAndLinksTheRecords() {
        ContentItem a = item("a", "Dependency injection");
        ContentItem b = item("b", "Inversion of control");

        EmbeddingRunResult result = embedPending();

        assertThat(result).isEqualTo(new EmbeddingRunResult(MODEL, 2, 2, 0, 0, 0, null));
        assertThat(provider.documentCalls).containsExactly(
                List.of("Dependency injection|About Dependency injection", "Inversion of control|About Inversion of control"));
        ContentItemEmbedding stored = embeddings.get(a.getId(), MODEL);
        assertThat(stored.getContentItemId()).isEqualTo(a.getId());
        assertThat(stored.getSourceId()).isEqualTo(SOURCE);
        assertThat(stored.getTextHash()).isEqualTo(EmbeddingText.of(a).hash());
        assertThat(stored.getVector()).containsExactly(
                FakeEmbeddingProvider.vectorFor("Dependency injection|About Dependency injection"));
        assertThat(embeddings.get(b.getId(), MODEL)).isNotNull();
        assertThat(items.countNeedingEmbedding()).isZero();
    }

    @Test
    void anItemThatAlreadyHasACurrentEmbeddingIsNotEmbeddedAgain() {
        ContentItem a = item("a", "Records");
        embeddings.upsert(ContentItemEmbedding.create(UUID.randomUUID(), a, EmbeddingText.of(a), MODEL,
                new float[] {1, 0, 0, 0}, NOW));
        int upsertsBefore = embeddings.upserts;

        EmbeddingRunResult result = embedPending();

        assertThat(result.alreadyEmbedded()).isEqualTo(1);
        assertThat(result.embedded()).isZero();
        assertThat(provider.documentCalls).isEmpty();
        assertThat(embeddings.upserts).isEqualTo(upsertsBefore);
        assertThat(items.findById(a.getId()).orElseThrow().isNeedsEmbedding()).isFalse();
    }

    @Test
    void aSecondPassFindsNothingToDo() {
        item("a", "Records");
        item("b", "Sealed classes");
        embedPending();

        EmbeddingRunResult second = embedPending();

        assertThat(second.checked()).isZero();
        assertThat(provider.documentsEmbedded()).isEqualTo(2);
    }

    @Test
    void scopeAllChecksEveryItemButOnlyEmbedsTheMissingOnes() {
        item("a", "Records");
        embedPending();
        ContentItem b = item("b", "Pattern matching");
        items.markEmbedded(b.getId(), b.getContentHash()); // flag cleared but no record: needs repair

        EmbeddingRunResult result = embedAll();

        assertThat(result.checked()).isEqualTo(2);
        assertThat(result.alreadyEmbedded()).isEqualTo(1);
        assertThat(result.embedded()).isEqualTo(1);
        assertThat(embeddings.get(b.getId(), MODEL)).isNotNull();
    }

    @Test
    void reEmbedsWhenTheTitleOrDescriptionChanged() {
        ContentItem a = item("a", "Old title");
        embedPending();
        ContentItem current = items.findById(a.getId()).orElseThrow();
        current.applyFeedEntry(Entries.withTitle(Entries.audio("a", "Old title"), "New title"), NOW);
        items.save(current);

        EmbeddingRunResult result = embedPending();

        assertThat(result.embedded()).isEqualTo(1);
        assertThat(embeddings.get(a.getId(), MODEL).isCurrentFor(EmbeddingText.of(current), MODEL)).isTrue();
        assertThat(embeddings.embeddings).hasSize(1);
    }

    @Test
    void doesNotReEmbedWhenOnlyFieldsOutsideTheTextChanged() {
        ContentItem a = item("a", "Records");
        embedPending();
        ContentItem current = items.findById(a.getId()).orElseThrow();
        current.overrideTags(Set.of("jdk"), NOW); // flags the item, text unchanged
        items.save(current);

        EmbeddingRunResult result = embedPending();

        assertThat(result.alreadyEmbedded()).isEqualTo(1);
        assertThat(result.embedded()).isZero();
        assertThat(provider.documentsEmbedded()).isEqualTo(1);
    }

    @Test
    void reEmbedsForADifferentModel() {
        ContentItem a = item("a", "Records");
        embedPending();
        provider.model = "fake-model@2";

        EmbeddingRunResult result = embedAll();

        assertThat(result.embedded()).isEqualTo(1);
        assertThat(embeddings.get(a.getId(), "fake-model@2")).isNotNull();
        assertThat(embeddings.get(a.getId(), MODEL)).isNotNull();
    }

    @Test
    void embedsInBatchesWithOneModelCallEach() {
        embedder = embedder(new ContentEmbedder.Settings(2, 5000));
        for (int i = 0; i < 5; i++) {
            item("e" + i, "Episode " + i);
        }

        EmbeddingRunResult result = embedPending();

        assertThat(result.embedded()).isEqualTo(5);
        assertThat(provider.documentCalls).extracting(List::size).containsExactly(2, 2, 1);
    }

    @Test
    void stopsAtTheMaximumItemsPerRun() {
        embedder = embedder(new ContentEmbedder.Settings(2, 3));
        for (int i = 0; i < 5; i++) {
            item("e" + i, "Episode " + i);
        }

        EmbeddingRunResult result = embedPending();

        assertThat(result.checked()).isEqualTo(3);
        assertThat(items.countNeedingEmbedding()).isEqualTo(2);
    }

    @Test
    void aFailingBatchIsRetriedItemByItemSoOnlyTheBadItemFails() {
        ContentItem good = item("a", "Good episode");
        ContentItem bad = item("b", "Broken episode");
        provider.failingFragments.add("Broken");

        EmbeddingRunResult result = embedPending();

        assertThat(result.embedded()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(embeddings.get(good.getId(), MODEL)).isNotNull();
        assertThat(embeddings.get(bad.getId(), MODEL)).isNull();
        assertThat(failures).singleElement().satisfies(f -> {
            assertThat(f.item().getId()).isEqualTo(bad.getId());
            assertThat(f.reason()).startsWith("Could not be embedded: model failed");
        });
        assertThat(items.findById(bad.getId()).orElseThrow().isNeedsEmbedding()).as("retried next run").isTrue();
    }

    @Test
    void theFlagIsClearedOnlyAfterTheRecordIsSaved() {
        ContentItem a = item("a", "Records");
        embeddings.failUpserts = true;

        EmbeddingRunResult result = embedPending();

        assertThat(result.failed()).isEqualTo(1);
        assertThat(items.findById(a.getId()).orElseThrow().isNeedsEmbedding()).isTrue();
        assertThat(items.markEmbeddedCalls).isZero();
    }

    @Test
    void stopsBetweenBatchesWhenCancelled() {
        embedder = embedder(new ContentEmbedder.Settings(1, 5000));
        item("a", "One");
        item("b", "Two");
        AtomicInteger checks = new AtomicInteger();

        EmbeddingRunResult result = embedder.execute(embedder.start().getValue(), EmbeddingScope.PENDING, 100,
                () -> checks.incrementAndGet() > 1, null);

        assertThat(result.embedded()).isEqualTo(1);
        assertThat(result.skippedReason()).isEqualTo(EmbeddingSkipReason.CANCELLED);
        assertThat(lock.held).isFalse();
    }

    @Test
    void isSkippedWhileAnotherPassHoldsTheLock() {
        item("a", "Records");
        lock.held = true;

        EmbeddingRunResult result = embedPending();

        assertThat(result.skippedReason()).isEqualTo(EmbeddingSkipReason.LOCK_HELD);
        assertThat(provider.documentCalls).isEmpty();
        Result<ContentEmbedder.StartedPass> start = embedder.start();
        assertThat(start.getErrorType()).isEqualTo(ErrorType.CONFLICT);
    }

    @Test
    void isSkippedWhenDisabled() {
        item("a", "Records");
        provider.enabled = false;

        assertThat(embedPending().skippedReason()).isEqualTo(EmbeddingSkipReason.DISABLED);
        assertThat(embedder.start().getErrorType()).isEqualTo(ErrorType.UNAVAILABLE);
        assertThat(lock.held).isFalse();
    }

    @Test
    void releasesTheLockAndRemembersTheLastPass() {
        item("a", "Records");

        EmbeddingRunResult result = embedPending();

        assertThat(lock.held).isFalse();
        assertThat(embedder.isRunning()).isFalse();
        assertThat(embedder.lastResult()).isEqualTo(result);
        assertThat(embedder.lastFinishedAt()).isEqualTo(NOW);
    }
}
