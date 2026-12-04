package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.embedding.domain.EmbeddingFailure;
import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunContext;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.port.CancellationSignal;
import com.jlearning.core.ingestion.port.IngestionLock;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The ingestion process (ING-01), split in two so a manual run can be started on the request thread
 * and executed in the background:
 * <ol>
 *   <li>{@link #start} checks the scope, takes the ingestion lock and records a {@code RUNNING} run.
 *       If another run holds the lock it fails with "Ingestion already running".</li>
 *   <li>{@link #execute} ingests each source on its own, so one failure doesn't stop the others,
 *       saves progress after each source, completes the run and releases the lock.</li>
 * </ol>
 * Every trigger and scope goes through {@link #execute}, so it is also where each source's ingestion
 * log entries are stored (ADM-05). Storing them is best effort and never changes the run. The
 * observer hears about each source as it starts and finishes, for live progress (console app).
 *
 * <p>After the sources, an <b>embedding phase</b> (ING-05) checks every content item still waiting for
 * an embedding and embeds the ones that don't have a current one (docs/semanticSearch.md §6). Its
 * result is recorded on the run, and items that can't be embedded are logged with stage
 * {@code EMBED}. Like logging, it never changes the run's status.
 */
public class IngestionRunner {

    public static final String ALREADY_RUNNING = "Ingestion already running.";

    private final ContentSourceRepository sources;
    private final IngestionRunRepository runs;
    private final IngestionLock lock;
    private final SourceIngester ingester;
    private final IngestionObserver observer;
    private final IngestionLogRepository ingestionLog;
    private final ContentEmbedder embedder;
    private final IdGenerator ids;
    private final Clock clock;

    /** A runner that keeps no ingestion log. */
    public IngestionRunner(ContentSourceRepository sources, IngestionRunRepository runs, IngestionLock lock,
                           SourceIngester ingester, IngestionObserver observer, IdGenerator ids, Clock clock) {
        this(sources, runs, lock, ingester, observer, IngestionLogRepository.NONE, ids, clock);
    }

    public IngestionRunner(ContentSourceRepository sources, IngestionRunRepository runs, IngestionLock lock,
                           SourceIngester ingester, IngestionObserver observer, IngestionLogRepository ingestionLog,
                           IdGenerator ids, Clock clock) {
        this(sources, runs, lock, ingester, observer, ingestionLog, null, ids, clock);
    }

    /** @param embedder runs the embedding phase after the sources; null for no embedding phase */
    public IngestionRunner(ContentSourceRepository sources, IngestionRunRepository runs, IngestionLock lock,
                           SourceIngester ingester, IngestionObserver observer, IngestionLogRepository ingestionLog,
                           ContentEmbedder embedder, IdGenerator ids, Clock clock) {
        this.embedder = embedder;
        this.ingestionLog = ingestionLog == null ? IngestionLogRepository.NONE : ingestionLog;
        this.sources = sources;
        this.runs = runs;
        this.lock = lock;
        this.ingester = ingester;
        this.observer = observer == null ? IngestionObserver.NONE : observer;
        this.ids = ids;
        this.clock = clock;
    }

    /** A run that holds the ingestion lock and is waiting for {@link #execute}. */
    public static final class StartedRun {
        private final IngestionRun run;
        private final IngestionLock.Lease lease;

        private StartedRun(IngestionRun run, IngestionLock.Lease lease) {
            this.run = run;
            this.lease = lease;
        }

        public IngestionRun run() {
            return run;
        }
    }

    /**
     * @param scopeSourceId the only source to ingest; null for every active, ingestion-enabled source
     * @param triggeredBy   the admin who asked; null for scheduled and automatic runs
     */
    public Result<StartedRun> start(IngestionTrigger trigger, UUID scopeSourceId, UUID triggeredBy) {
        if (trigger == null) {
            return Result.invalid("trigger", "Trigger is required.");
        }
        ContentSource scope = null;
        if (scopeSourceId != null) {
            Optional<ContentSource> found = sources.findById(scopeSourceId);
            if (found.isEmpty()) {
                return Result.notFound("Content source not found.");
            }
            scope = found.get();
            if (!scope.isActive()) {
                return Result.invalid("sourceId", "This source is inactive. Reactivate it before running ingestion.");
            }
            if (!scope.isIngestionEnabled()) {
                return Result.invalid("sourceId", "Ingestion is paused for this source. Resume it before running ingestion.");
            }
        }

        Optional<IngestionLock.Lease> lease = lock.tryAcquire();
        if (lease.isEmpty()) {
            return Result.failure(ErrorType.CONFLICT, ALREADY_RUNNING);
        }
        try {
            Instant now = clock.now();
            closeAbandonedRuns(now);
            IngestionRun run = IngestionRun.start(ids.newId(), trigger, triggeredBy, scopeSourceId,
                    scope == null ? null : scope.getName(), now);
            runs.save(run);
            return Result.ok(new StartedRun(run, lease.get()));
        } catch (RuntimeException e) {
            lease.get().close();
            throw e;
        }
    }

    /** Ingests every source in the run's scope, completes the run and releases the lock. */
    public IngestionRun execute(StartedRun started) {
        return execute(started, CancellationSignal.NONE);
    }

    /**
     * As {@link #execute(StartedRun)}, but checks {@code cancellation} before each source. When it is
     * set, the run is aborted with the sources done so far; the lock is released as usual.
     */
    public IngestionRun execute(StartedRun started, CancellationSignal cancellation) {
        IngestionRun run = started.run;
        CancellationSignal cancel = cancellation == null ? CancellationSignal.NONE : cancellation;
        RunContext context = RunContext.of(run);
        try {
            List<UUID> targets = targets(run);
            int total = targets.size();
            notify(() -> observer.runStarted(run, total));
            int position = 0;
            for (UUID sourceId : targets) {
                if (cancel.isCancellationRequested()) {
                    run.abort(cancelledReason(position, total), clock.now());
                    break;
                }
                int current = ++position;
                // Reloaded one at a time: an admin may pause or deactivate a source mid-run.
                Optional<ContentSource> source = sources.findById(sourceId).filter(ContentSource::isIngestible);
                if (source.isEmpty()) {
                    notify(() -> observer.sourceSkipped(run, sourceId, current, total));
                    continue;
                }
                notify(() -> observer.sourceStarted(run, source.get(), current, total));
                SourceIngestion ingested = ingestOne(source.get(), context);
                // Before the run is saved, so a source shown as finished already has its log rows.
                appendLog(run, source.get().getId(), ingested.logEntries());
                run.addSourceResult(ingested.result());
                runs.save(run);
                notify(() -> observer.sourceFinished(run, ingested.result(), current, total));
            }
            if (run.isRunning()) {
                embed(run, context, cancel);
                run.complete(clock.now());
            }
        } catch (RuntimeException e) {
            run.abort("Ingestion stopped unexpectedly: " + SourceIngester.describe(e), clock.now());
        } finally {
            try {
                runs.save(run);
            } finally {
                started.lease.close();
            }
        }
        notify(() -> observer.runFinished(run));
        return run;
    }

    /** The failure reason of a run cancelled before source {@code done + 1} of {@code total}. */
    public static String cancelledReason(int done, int total) {
        return "Cancelled by operator after " + done + " of " + total + " sources.";
    }

    /** Releases the lock and marks the run failed, for a run that was started but can't be executed. */
    public void abandon(StartedRun started, String reason) {
        try {
            started.run.abort(reason, clock.now());
            runs.save(started.run);
        } finally {
            started.lease.close();
        }
    }

    private SourceIngestion ingestOne(ContentSource source, RunContext context) {
        Instant began = clock.now();
        try {
            return ingester.ingest(source, context);
        } catch (RuntimeException e) {
            String reason = "Unexpected error: " + SourceIngester.describe(e);
            return new SourceIngestion(
                    SourceRunResult.failed(source.getId(), source.getName(), reason,
                            Duration.between(began, clock.now()).toMillis()),
                    List.of(IngestionLogEntry.sourceFailed(ids.newId(), context, source, FailureStage.UNEXPECTED,
                            reason, clock.now())));
        }
    }

    /**
     * ING-05 embedding phase. Every failure is caught: an item that can't be embedded is still saved,
     * stays pending and is retried next run.
     */
    private void embed(IngestionRun run, RunContext context, CancellationSignal cancel) {
        if (embedder == null) {
            return;
        }
        if (!embedder.isEnabled()) {
            run.recordEmbedding(EmbeddingRunResult.skipped(null, EmbeddingSkipReason.DISABLED));
            return;
        }
        long pending;
        try {
            pending = embedder.pendingCount();
        } catch (RuntimeException e) {
            pending = -1;
        }
        long pendingCount = pending;
        notify(() -> observer.embeddingStarted(run, pendingCount));

        List<EmbeddingFailure> failures = new ArrayList<>();
        EmbeddingRunResult result;
        try {
            result = embedder.embedPending(cancel, new ContentEmbedder.Listener() {
                @Override
                public void itemFailed(EmbeddingFailure failure) {
                    failures.add(failure);
                }
            });
        } catch (RuntimeException e) {
            result = EmbeddingRunResult.skipped(embedder.model(), EmbeddingSkipReason.ERROR);
        }
        run.recordEmbedding(result);
        appendEmbeddingFailures(run, context, failures);
        EmbeddingRunResult finished = result;
        notify(() -> observer.embeddingFinished(run, finished));
    }

    private void appendEmbeddingFailures(IngestionRun run, RunContext context, List<EmbeddingFailure> failures) {
        Map<UUID, String> sourceNames = new HashMap<>();
        Map<UUID, List<IngestionLogEntry>> bySource = new LinkedHashMap<>();
        for (EmbeddingFailure failure : failures) {
            UUID sourceId = failure.item().getSourceId();
            String sourceName = sourceNames.computeIfAbsent(sourceId, this::sourceName);
            bySource.computeIfAbsent(sourceId, id -> new ArrayList<>()).add(IngestionLogEntry.itemFailed(ids.newId(),
                    context, sourceId, sourceName, failure.item().getId(), failure.item().getExternalId(),
                    failure.item().getTitle(), FailureStage.EMBED, failure.reason(), clock.now()));
        }
        bySource.forEach((sourceId, entries) -> appendLog(run, sourceId, entries));
    }

    private String sourceName(UUID sourceId) {
        try {
            return sources.findById(sourceId).map(ContentSource::getName).orElse("(deleted source)");
        } catch (RuntimeException e) {
            return "(unknown source)";
        }
    }

    /** Stores a source's log entries. A failure is reported to the observer and otherwise ignored. */
    private void appendLog(IngestionRun run, UUID sourceId, List<IngestionLogEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        try {
            observer.entriesProduced(entries);
        } catch (RuntimeException ignored) {
            // Logging must never change the outcome of a run.
        }
        try {
            ingestionLog.appendAll(entries);
        } catch (RuntimeException e) {
            try {
                observer.logWriteFailed(run, sourceId, entries.size(), e);
            } catch (RuntimeException ignored) {
                // As above.
            }
        }
    }

    /** Logging, metrics and progress must never change the outcome of a run. */
    private static void notify(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException ignored) {
            // As above.
        }
    }

    private List<UUID> targets(IngestionRun run) {
        if (run.getScopeSourceId() != null) {
            return List.of(run.getScopeSourceId());
        }
        return sources.findIngestible().stream().map(ContentSource::getId).toList();
    }

    /**
     * Holding the lock proves no other run is executing, so any run still marked {@code RUNNING}
     * belongs to a process that stopped part-way. Close it so the history doesn't show it forever.
     */
    private void closeAbandonedRuns(Instant now) {
        for (IngestionRun stale : runs.findRunning()) {
            stale.abort(IngestionRun.INTERRUPTED, now);
            runs.save(stale);
        }
    }
}
