package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.embedding.domain.EmbeddingScope;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeEmbeddingLock;
import com.jlearning.core.support.FakeEmbeddingProvider;
import com.jlearning.core.support.FakeVectorSearch;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentItemEmbeddingRepository;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.SequentialIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PopulateEmbeddingsHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");

    private InMemoryContentItemRepository items;
    private InMemoryContentItemEmbeddingRepository embeddings;
    private FakeEmbeddingProvider provider;
    private FakeEmbeddingLock lock;
    private List<Runnable> queued;
    private ContentEmbedder embedder;
    private PopulateEmbeddingsHandler populate;
    private GetEmbeddingStatusHandler status;

    @BeforeEach
    void setUp() {
        items = new InMemoryContentItemRepository();
        embeddings = new InMemoryContentItemEmbeddingRepository();
        provider = new FakeEmbeddingProvider();
        lock = new FakeEmbeddingLock();
        queued = new ArrayList<>();
        embedder = new ContentEmbedder(items, embeddings, provider, lock, new SequentialIds(), new FixedClock(NOW),
                ContentEmbedder.Settings.DEFAULTS);
        populate = new PopulateEmbeddingsHandler(embedder, queued::add);
        status = new GetEmbeddingStatusHandler(embedder, items, embeddings, new FakeVectorSearch());
        for (int i = 0; i < 3; i++) {
            items.save(ContentItem.fromFeedEntry(UUID.randomUUID(), UUID.randomUUID(),
                    Entries.audio("e" + i, "Episode " + i), NOW));
        }
    }

    @Test
    void startsInTheBackgroundAndHoldsTheLockUntilDone() {
        Result<PopulateEmbeddingsStarted> result = populate.handle(new PopulateEmbeddingsCommand(null));

        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        assertThat(result.getValue()).isEqualTo(
                new PopulateEmbeddingsStarted(EmbeddingScope.PENDING, FakeEmbeddingProvider.MODEL, 3));
        assertThat(result.getMessages()).containsExactly("Embedding 3 pending content items.");
        assertThat(lock.held).isTrue();
        assertThat(provider.documentCalls).isEmpty();

        queued.get(0).run();

        assertThat(lock.held).isFalse();
        assertThat(embeddings.embeddings).hasSize(3);
    }

    @Test
    void aSecondRequestWhileRunningIsAConflict() {
        populate.handle(new PopulateEmbeddingsCommand(EmbeddingScope.ALL));

        Result<PopulateEmbeddingsStarted> second = populate.handle(new PopulateEmbeddingsCommand(EmbeddingScope.ALL));

        assertThat(second.getErrorType()).isEqualTo(ErrorType.CONFLICT);
        assertThat(second.getMessages()).containsExactly(ContentEmbedder.ALREADY_RUNNING);
        assertThat(queued).hasSize(1);
    }

    @Test
    void isUnavailableWhenEmbeddingsAreOff() {
        provider.enabled = false;

        assertThat(populate.handle(new PopulateEmbeddingsCommand(null)).getErrorType())
                .isEqualTo(ErrorType.UNAVAILABLE);
        assertThat(queued).isEmpty();
    }

    @Test
    void releasesTheLockIfTheBackgroundTaskCannotBeQueued() {
        populate = new PopulateEmbeddingsHandler(embedder, task -> {
            throw new IllegalStateException("queue full");
        });

        assertThat(populate.handle(new PopulateEmbeddingsCommand(null)).getErrorType())
                .isEqualTo(ErrorType.UNEXPECTED);
        assertThat(lock.held).isFalse();
    }

    @Test
    void statusShowsCoverageBeforeAndAfter() {
        EmbeddingStatusView before = status.handle(new GetEmbeddingStatusQuery()).getValue();
        assertThat(before.enabled()).isTrue();
        assertThat(before.model()).isEqualTo(FakeEmbeddingProvider.MODEL);
        assertThat(before.dimensions()).isEqualTo(FakeEmbeddingProvider.DIMENSIONS);
        assertThat(before.totalItems()).isEqualTo(3);
        assertThat(before.embeddedItems()).isZero();
        assertThat(before.pendingItems()).isEqualTo(3);
        assertThat(before.indexStatus()).isEqualTo(VectorSearch.VectorIndexStatus.READY);
        assertThat(before.lastPass()).isNull();

        populate.handle(new PopulateEmbeddingsCommand(null));
        queued.get(0).run();

        EmbeddingStatusView after = status.handle(new GetEmbeddingStatusQuery()).getValue();
        assertThat(after.embeddedItems()).isEqualTo(3);
        assertThat(after.pendingItems()).isZero();
        assertThat(after.populateRunning()).isFalse();
        assertThat(after.lastPass().embedded()).isEqualTo(3);
    }

    @Test
    void statusWhenDisabled() {
        provider.enabled = false;

        EmbeddingStatusView view = status.handle(new GetEmbeddingStatusQuery()).getValue();

        assertThat(view.enabled()).isFalse();
        assertThat(view.model()).isNull();
        assertThat(view.embeddedItems()).isZero();
        assertThat(view.pendingItems()).isEqualTo(3);
        assertThat(view.indexStatus()).isEqualTo(VectorSearch.VectorIndexStatus.MISSING);
    }
}
