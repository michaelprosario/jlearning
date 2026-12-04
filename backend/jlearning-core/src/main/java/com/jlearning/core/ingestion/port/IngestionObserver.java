package com.jlearning.core.ingestion.port;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.SourceRunResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Port told about ingestion activity, for logging, metrics and live progress (ING-01, ADM-05).
 * Every method but {@link #runFinished} has a no-op default. An observer that throws never changes
 * the outcome of a run.
 */
@FunctionalInterface
public interface IngestionObserver {

    IngestionObserver NONE = run -> { };

    void runFinished(IngestionRun run);

    /** The run is about to ingest {@code sourceCount} sources (its scope has just been resolved). */
    default void runStarted(IngestionRun run, int sourceCount) {
    }

    /** Source {@code position} of {@code total} (1-based) is about to be fetched. */
    default void sourceStarted(IngestionRun run, ContentSource source, int position, int total) {
    }

    /** A source was skipped because it was paused or deactivated after the run began. */
    default void sourceSkipped(IngestionRun run, UUID sourceId, int position, int total) {
    }

    /** A source finished: its counts, status and errors. */
    default void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
    }

    /** The log entries for one source, just before they are stored. */
    default void entriesProduced(List<IngestionLogEntry> entries) {
    }

    /** ING-05: the run's embedding phase is starting, with {@code pendingCount} items waiting. */
    default void embeddingStarted(IngestionRun run, long pendingCount) {
    }

    /** ING-05: the run's embedding phase finished (or was skipped; see its {@code skippedReason}). */
    default void embeddingFinished(IngestionRun run, EmbeddingRunResult result) {
    }

    /** Storing a source's log entries failed. Ingestion carries on regardless. */
    default void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) {
    }

    /** Tells each observer in turn. One observer throwing never stops the others from being told. */
    static IngestionObserver composite(IngestionObserver... observers) {
        List<IngestionObserver> all = new ArrayList<>();
        for (IngestionObserver o : observers) {
            if (o != null) {
                all.add(o);
            }
        }
        return new Composite(List.copyOf(all));
    }

    /** See {@link #composite}. */
    final class Composite implements IngestionObserver {

        private final List<IngestionObserver> observers;

        private Composite(List<IngestionObserver> observers) {
            this.observers = Objects.requireNonNull(observers);
        }

        private void each(Consumer<IngestionObserver> call) {
            for (IngestionObserver o : observers) {
                try {
                    call.accept(o);
                } catch (RuntimeException ignored) {
                    // One observer's failure must not keep the others from being told.
                }
            }
        }

        @Override
        public void runFinished(IngestionRun run) {
            each(o -> o.runFinished(run));
        }

        @Override
        public void runStarted(IngestionRun run, int sourceCount) {
            each(o -> o.runStarted(run, sourceCount));
        }

        @Override
        public void sourceStarted(IngestionRun run, ContentSource source, int position, int total) {
            each(o -> o.sourceStarted(run, source, position, total));
        }

        @Override
        public void sourceSkipped(IngestionRun run, UUID sourceId, int position, int total) {
            each(o -> o.sourceSkipped(run, sourceId, position, total));
        }

        @Override
        public void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
            each(o -> o.sourceFinished(run, result, position, total));
        }

        @Override
        public void entriesProduced(List<IngestionLogEntry> entries) {
            each(o -> o.entriesProduced(entries));
        }

        @Override
        public void embeddingStarted(IngestionRun run, long pendingCount) {
            each(o -> o.embeddingStarted(run, pendingCount));
        }

        @Override
        public void embeddingFinished(IngestionRun run, EmbeddingRunResult result) {
            each(o -> o.embeddingFinished(run, result));
        }

        @Override
        public void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) {
            each(o -> o.logWriteFailed(run, sourceId, entryCount, error));
        }
    }
}
