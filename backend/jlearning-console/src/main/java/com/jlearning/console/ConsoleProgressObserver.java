package com.jlearning.console;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.console.ConsoleArguments.Output;
import com.jlearning.console.ConsolePrinter.Mark;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.port.IngestionObserver;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Turns ingestion progress into console lines (docs/ingestionConsoleApp.md §6): one line when each
 * source starts and one when it ends, with its position in the run, item failures indented underneath,
 * and a "still working on …" heartbeat for slow sources. The run summary is printed by {@link IngestCommand}.
 */
public class ConsoleProgressObserver implements IngestionObserver, AutoCloseable {

    private final ConsolePrinter printer;
    private final Duration heartbeat;
    private final ScheduledExecutorService timer;

    private volatile Output output = Output.NORMAL;
    private ScheduledFuture<?> pendingHeartbeat;
    private int skippedSources;

    public ConsoleProgressObserver(ConsolePrinter printer, Duration heartbeat) {
        this.printer = printer;
        this.heartbeat = heartbeat == null || heartbeat.isZero() || heartbeat.isNegative() ? null : heartbeat;
        this.timer = this.heartbeat == null ? null : Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "ingestion-console-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Set from the command line before the run starts. */
    public void setOutput(Output output) {
        this.output = output == null ? Output.NORMAL : output;
    }

    /** Sources skipped in the last run because they were paused or deactivated while it ran. */
    public int skippedSources() {
        return skippedSources;
    }

    private boolean quiet() {
        return output == Output.QUIET;
    }

    @Override
    public void runStarted(IngestionRun run, int sourceCount) {
        skippedSources = 0;
        if (!quiet()) {
            printer.event("Run " + run.getId() + " started: " + sourceCount
                    + (sourceCount == 1 ? " source" : " sources") + " to ingest");
        }
    }

    @Override
    public void sourceStarted(IngestionRun run, ContentSource source, int position, int total) {
        if (quiet()) {
            return;
        }
        String prefix = position(position, total);
        printer.event(prefix + " " + printer.mark(Mark.START) + " " + printer.bold(source.getName())
                + printer.dim(" (" + source.getType() + ")"));
        startHeartbeat(prefix, source.getName());
    }

    @Override
    public void sourceSkipped(IngestionRun run, UUID sourceId, int position, int total) {
        skippedSources++;
        if (!quiet()) {
            printer.event(position(position, total) + " " + printer.mark(Mark.SKIP)
                    + " skipped: paused or deactivated during the run");
        }
    }

    @Override
    public void entriesProduced(List<IngestionLogEntry> entries) {
        stopHeartbeat();
        if (quiet()) {
            return;
        }
        for (IngestionLogEntry e : entries) {
            if (e.outcome() == IngestionLogOutcome.ITEM_FAILED) {
                printer.line(indent() + printer.mark(Mark.FAIL) + " item " + title(e) + ": " + e.reason());
            } else if (output == Output.VERBOSE && e.outcome() == IngestionLogOutcome.ADDED) {
                printer.line(indent() + "+ added " + title(e));
            } else if (output == Output.VERBOSE && e.outcome() == IngestionLogOutcome.UPDATED) {
                printer.line(indent() + "~ updated " + title(e));
            }
            // SOURCE_FAILED is shown on the source's result line.
        }
    }

    @Override
    public void embeddingStarted(IngestionRun run, long pendingCount) {
        if (!quiet()) {
            printer.event(printer.mark(Mark.START) + " Embedding " + (pendingCount < 0 ? "pending" : pendingCount)
                    + (pendingCount == 1 ? " item" : " items") + " waiting for an embedding");
        }
    }

    @Override
    public void embeddingFinished(IngestionRun run, EmbeddingRunResult result) {
        if (quiet() && result.failed() == 0) {
            return;
        }
        printer.event(EmbedCommand.describe(printer, result));
    }

    @Override
    public void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) {
        stopHeartbeat();
        if (quiet()) {
            return;
        }
        String took = printer.dim(ConsolePrinter.duration(result.durationMs()));
        String name = printer.bold(result.sourceName());
        String line = switch (result.status()) {
            case NOT_MODIFIED -> printer.mark(Mark.NOT_MODIFIED) + " " + name + " · not modified (304) · " + took;
            case FAILED -> printer.mark(Mark.FAIL) + " " + name + " · FAILED: "
                    + (result.errors().isEmpty() ? "unknown error" : result.errors().get(0)) + " · " + took;
            case SUCCEEDED -> printer.mark(result.failed() > 0 ? Mark.WARN : Mark.OK) + " " + name + " · "
                    + counts(result) + " · " + took;
        };
        printer.event(position(position, total) + " " + line);
    }

    @Override
    public void runFinished(IngestionRun run) {
        stopHeartbeat();
    }

    @Override
    public void close() {
        if (timer != null) {
            timer.shutdownNow();
        }
    }

    static String counts(SourceRunResult r) {
        List<String> parts = new ArrayList<>();
        if (r.added() > 0) {
            parts.add("+" + r.added() + " added");
        }
        if (r.updated() > 0) {
            parts.add(r.updated() + " updated");
        }
        if (r.skipped() > 0) {
            parts.add(r.skipped() + " skipped");
        }
        if (r.failed() > 0) {
            parts.add(r.failed() + (r.failed() == 1 ? " item failed" : " items failed"));
        }
        return parts.isEmpty() ? "no items in feed" : String.join(" · ", parts);
    }

    /** {@code [ 3/12]}: the position padded to the width of the total, so the lines line up. */
    static String position(int position, int total) {
        int width = String.valueOf(Math.max(total, 1)).length();
        return "[" + String.format("%" + width + "d", position) + "/" + total + "]";
    }

    private static String title(IngestionLogEntry e) {
        if (e.itemTitle() != null) {
            return "\"" + e.itemTitle() + "\"";
        }
        return e.externalId() != null ? e.externalId() : "(untitled)";
    }

    private static String indent() {
        return "            ";
    }

    private synchronized void startHeartbeat(String prefix, String sourceName) {
        stopHeartbeat();
        if (timer == null) {
            return;
        }
        Instant started = printer.clock().now();
        long every = heartbeat.toMillis();
        pendingHeartbeat = timer.scheduleAtFixedRate(() -> {
            long waited = Duration.between(started, printer.clock().now()).toSeconds();
            printer.event(prefix + " " + printer.mark(Mark.WAIT) + " still working on " + sourceName
                    + " (" + waited + "s)");
        }, every, every, TimeUnit.MILLISECONDS);
    }

    private synchronized void stopHeartbeat() {
        if (pendingHeartbeat != null) {
            pendingHeartbeat.cancel(false);
            pendingHeartbeat = null;
        }
    }
}
