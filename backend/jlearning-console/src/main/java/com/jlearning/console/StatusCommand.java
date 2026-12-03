package com.jlearning.console;

import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsHandler;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsQuery;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** {@code status}: the most recent runs, newest first, and whether one is running now (§6.3). */
public class StatusCommand {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneOffset.UTC);
    private static final String ROW = "  %-19s  %-12s  %-16s  %9s  %7s  %6s  %7s  %6s";

    private final GetIngestionRunsHandler runs;
    private final ConsolePrinter printer;

    public StatusCommand(GetIngestionRunsHandler runs, ConsolePrinter printer) {
        this.runs = runs;
        this.printer = printer;
    }

    public int run(ConsoleArguments args) {
        Result<PageResult<IngestionRunSummary>> result = runs.handle(new GetIngestionRunsQuery(0, args.limit()));
        if (result.isFailure()) {
            printer.error("Could not read the run history: " + String.join(" ", result.getMessages()));
            return ExitCodes.FAILED;
        }
        List<IngestionRunSummary> items = result.getValue().items();
        if (items.isEmpty()) {
            printer.line("No ingestion runs yet.");
            return ExitCodes.OK;
        }
        printer.line(printer.bold("Recent ingestion runs") + " (newest first, times UTC, "
                + result.getValue().totalItems() + " in total)");
        printer.line(String.format(ROW, "STARTED", "TRIGGER", "STATUS", "DURATION", "SOURCES", "ADDED", "UPDATED",
                "FAILED"));
        Instant now = printer.clock().now();
        for (IngestionRunSummary r : items) {
            RunTotals t = r.totals();
            Instant end = r.finishedAt() == null ? now : r.finishedAt();
            String took = ConsolePrinter.duration(Duration.between(r.startedAt(), end).toMillis())
                    + (r.finishedAt() == null ? "+" : "");
            String sources = t.sourcesFailed() > 0 ? t.sourcesProcessed() + "/" + t.sourcesFailed() + "!"
                    : String.valueOf(t.sourcesProcessed());
            printer.line(String.format(ROW, WHEN.format(r.startedAt()), r.trigger(), r.status(), took, sources,
                    t.added(), t.updated(), t.failed()));
            if (r.failureReason() != null) {
                printer.line("      " + printer.dim(r.failureReason()));
            }
        }
        items.stream().filter(r -> r.status() == RunStatus.RUNNING).findFirst().ifPresent(r ->
                printer.line("A run is in progress now: " + r.id() + ", started " + WHEN.format(r.startedAt())
                        + " UTC."));
        return ExitCodes.OK;
    }
}
