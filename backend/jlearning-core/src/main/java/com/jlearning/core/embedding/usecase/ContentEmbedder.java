package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.embedding.domain.ContentItemEmbedding;
import com.jlearning.core.embedding.domain.EmbeddingFailure;
import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingScope;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.embedding.domain.EmbeddingText;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;
import com.jlearning.core.embedding.port.EmbeddingLock;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.ingestion.port.CancellationSignal;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Creates embedding records for content items (ING-05, ADM-06; docs/semanticSearch.md §6.2). Used by
 * the ingestion run's embedding phase, the admin's Populate embeddings and the console's {@code embed}.
 *
 * <p>Items are read in batches. For each batch, existing records are looked up first: an item that
 * already has an embedding by the configured model, made from the same {@code title|description}
 * text, is <b>not embedded again</b>; only its backlog flag is cleared. The rest are embedded with one
 * model call per batch. If a batch fails, its items are retried one at a time, so one bad item can't
 * fail its neighbours. The record is stored before the flag is cleared, so a pass that stops between
 * the two writes never embeds twice and never loses an embedding.
 *
 * <p>Like {@code IngestionRunner}, a pass is split in two so an admin request can report "already
 * running" straight away and run the work in the background: {@link #start} takes the embedding lock,
 * {@link #execute} does the work and releases it.
 */
public class ContentEmbedder {

    public static final String DISABLED_MESSAGE =
            "Embeddings are turned off. Set EMBEDDING_ENABLED=true and provide the model files.";
    public static final String ALREADY_RUNNING = "Embedding already running.";

    /**
     * @param batchSize       items per model call
     * @param maxItemsPerRun  most items an ingestion run's embedding phase checks; the rest wait for the next run
     */
    public record Settings(int batchSize, int maxItemsPerRun) {
        public static final Settings DEFAULTS = new Settings(32, 5000);

        public Settings {
            batchSize = batchSize < 1 ? DEFAULTS.batchSize() : batchSize;
            maxItemsPerRun = maxItemsPerRun < 1 ? DEFAULTS.maxItemsPerRun() : maxItemsPerRun;
        }
    }

    /** Told about a pass as it goes. Exceptions it throws are ignored. */
    public interface Listener {
        Listener NONE = new Listener() {
        };

        /** An item could not be embedded; it stays pending. */
        default void itemFailed(EmbeddingFailure failure) {
        }

        /** A batch finished; {@code soFar} holds the running totals. */
        default void batchFinished(EmbeddingRunResult soFar) {
        }
    }

    /** A pass that holds the embedding lock and is waiting for {@link #execute}. */
    public static final class StartedPass {
        private final EmbeddingLock.Lease lease;

        private StartedPass(EmbeddingLock.Lease lease) {
            this.lease = lease;
        }
    }

    private final ContentItemRepository items;
    private final ContentItemEmbeddingRepository embeddings;
    private final EmbeddingProvider provider;
    private final EmbeddingLock lock;
    private final IdGenerator ids;
    private final Clock clock;
    private final Settings settings;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile EmbeddingRunResult lastResult;
    private volatile Instant lastFinishedAt;

    public ContentEmbedder(ContentItemRepository items, ContentItemEmbeddingRepository embeddings,
                           EmbeddingProvider provider, EmbeddingLock lock, IdGenerator ids, Clock clock,
                           Settings settings) {
        this.items = items;
        this.embeddings = embeddings;
        this.provider = provider == null ? EmbeddingProvider.DISABLED : provider;
        this.lock = lock;
        this.ids = ids;
        this.clock = clock;
        this.settings = settings == null ? Settings.DEFAULTS : settings;
    }

    public boolean isEnabled() {
        return provider.isEnabled();
    }

    public String model() {
        return provider.model();
    }

    public int dimensions() {
        return provider.dimensions();
    }

    public Settings settings() {
        return settings;
    }

    /** Whether a pass is running in this process. */
    public boolean isRunning() {
        return running.get();
    }

    /** The last pass this process finished, or null. */
    public EmbeddingRunResult lastResult() {
        return lastResult;
    }

    public Instant lastFinishedAt() {
        return lastFinishedAt;
    }

    /** Takes the embedding lock. Fails with {@code UNAVAILABLE} when disabled, {@code CONFLICT} when held. */
    public Result<StartedPass> start() {
        if (!provider.isEnabled()) {
            return Result.failure(ErrorType.UNAVAILABLE, DISABLED_MESSAGE);
        }
        return lock.tryAcquire()
                .<Result<StartedPass>>map(lease -> Result.ok(new StartedPass(lease)))
                .orElseGet(() -> Result.failure(ErrorType.CONFLICT, ALREADY_RUNNING));
    }

    /** Releases a started pass that won't be executed. */
    public void release(StartedPass pass) {
        pass.lease.close();
    }

    /** The ingestion run's embedding phase: the pending backlog, at most {@code maxItemsPerRun} items. */
    public EmbeddingRunResult embedPending(CancellationSignal cancellation, Listener listener) {
        if (cancellation != null && cancellation.isCancellationRequested()) {
            return EmbeddingRunResult.skipped(provider.model(), EmbeddingSkipReason.CANCELLED);
        }
        Result<StartedPass> started = start();
        if (started.isFailure()) {
            return EmbeddingRunResult.skipped(provider.model(), started.getErrorType() == ErrorType.CONFLICT
                    ? EmbeddingSkipReason.LOCK_HELD : EmbeddingSkipReason.DISABLED);
        }
        return execute(started.getValue(), EmbeddingScope.PENDING, settings.maxItemsPerRun(), cancellation, listener);
    }

    /** Runs a started pass over {@code scope}, checking at most {@code maxItems} items, then releases the lock. */
    public EmbeddingRunResult execute(StartedPass pass, EmbeddingScope scope, int maxItems,
                                      CancellationSignal cancellation, Listener listener) {
        CancellationSignal cancel = cancellation == null ? CancellationSignal.NONE : cancellation;
        Listener events = listener == null ? Listener.NONE : listener;
        String model = provider.model();
        Instant started = clock.now();
        Counts counts = new Counts();
        running.set(true);
        try {
            UUID cursor = null;
            while (counts.checked < maxItems) {
                if (cancel.isCancellationRequested()) {
                    counts.skippedReason = EmbeddingSkipReason.CANCELLED;
                    break;
                }
                int size = Math.min(settings.batchSize(), maxItems - counts.checked);
                List<ContentItem> page = scope == EmbeddingScope.ALL
                        ? items.findPage(cursor, size)
                        : items.findNeedingEmbedding(cursor, size);
                if (page.isEmpty()) {
                    break;
                }
                embedBatch(page, model, counts, events);
                cursor = page.get(page.size() - 1).getId();
                EmbeddingRunResult soFar = counts.result(model, Duration.between(started, clock.now()).toMillis());
                quietly(() -> events.batchFinished(soFar));
            }
        } finally {
            running.set(false);
            pass.lease.close();
        }
        EmbeddingRunResult result = counts.result(model, Duration.between(started, clock.now()).toMillis());
        lastResult = result;
        lastFinishedAt = clock.now();
        return result;
    }

    /** How many items are flagged as needing an embedding. */
    public long pendingCount() {
        return items.countNeedingEmbedding();
    }

    private void embedBatch(List<ContentItem> page, String model, Counts counts, Listener events) {
        counts.checked += page.size();
        Map<UUID, ContentItemEmbedding> existing =
                embeddings.findByContentItemIds(page.stream().map(ContentItem::getId).toList(), model);

        List<ContentItem> toEmbed = new ArrayList<>();
        List<EmbeddingText> texts = new ArrayList<>();
        for (ContentItem item : page) {
            EmbeddingText text = EmbeddingText.of(item);
            ContentItemEmbedding current = existing.get(item.getId());
            if (current != null && current.isCurrentFor(text, model)) {
                counts.alreadyEmbedded++;
                if (item.isNeedsEmbedding()) {
                    clearFlag(item);
                }
            } else {
                toEmbed.add(item);
                texts.add(text);
            }
        }
        if (toEmbed.isEmpty()) {
            return;
        }

        List<float[]> vectors = embedAll(texts);
        for (int i = 0; i < toEmbed.size(); i++) {
            ContentItem item = toEmbed.get(i);
            try {
                float[] vector = vectors == null ? embedOne(texts.get(i)) : vectors.get(i);
                embeddings.upsert(ContentItemEmbedding.create(ids.newId(), item, texts.get(i), model, vector,
                        clock.now()));
                clearFlag(item);
                counts.embedded++;
            } catch (RuntimeException e) {
                counts.failed++;
                EmbeddingFailure failure = new EmbeddingFailure(item, "Could not be embedded: " + describe(e));
                quietly(() -> events.itemFailed(failure));
            }
        }
    }

    /** One model call for the batch, or null if it failed, so the caller retries item by item. */
    private List<float[]> embedAll(List<EmbeddingText> texts) {
        try {
            List<float[]> vectors = provider.embedDocuments(texts.stream().map(EmbeddingText::text).toList());
            return vectors != null && vectors.size() == texts.size() ? vectors : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private float[] embedOne(EmbeddingText text) {
        List<float[]> vectors = provider.embedDocuments(List.of(text.text()));
        if (vectors == null || vectors.size() != 1) {
            throw new IllegalStateException("The model returned no vector.");
        }
        return vectors.get(0);
    }

    /** Best effort: if it fails the item stays flagged, and the next pass finds a current record and skips it. */
    private void clearFlag(ContentItem item) {
        try {
            items.markEmbedded(item.getId(), item.getContentHash());
        } catch (RuntimeException ignored) {
            // See above.
        }
    }

    private static void quietly(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException ignored) {
            // Listeners must never change the outcome of a pass.
        }
    }

    static String describe(RuntimeException e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static final class Counts {
        int checked;
        int embedded;
        int alreadyEmbedded;
        int failed;
        EmbeddingSkipReason skippedReason;

        EmbeddingRunResult result(String model, long durationMs) {
            return new EmbeddingRunResult(model, checked, embedded, alreadyEmbedded, failed, durationMs,
                    skippedReason);
        }
    }
}
