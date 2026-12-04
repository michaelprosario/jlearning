package com.jlearning.console;

import com.jlearning.console.ConsoleArguments.Output;
import com.jlearning.console.ConsolePrinter.Mark;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsHandler;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsQuery;
import com.jlearning.core.ingestion.usecase.IngestContentSourcesCommand;
import com.jlearning.core.ingestion.usecase.IngestContentSourcesHandler;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Runs one ingestion pass with live progress and a summary, and returns the exit code (§5–§7). */
public class IngestCommand {

    static final int MAX_FAILURE_LINES = 10;

    private final IngestContentSourcesHandler handler;
    private final GetIngestionRunsHandler runs;
    private final ConsoleProgressObserver progress;
    private final GracefulShutdown shutdown;
    private final ConsolePrinter printer;
    private final ConsoleSettings settings;

    /** What the header and summary show about where the console is pointed. */
    public record ConsoleSettings(String mongoUri, String logFile) {
    }

    public IngestCommand(IngestContentSourcesHandler handler, GetIngestionRunsHandler runs,
                         ConsoleProgressObserver progress, GracefulShutdown shutdown, ConsolePrinter printer,
                         ConsoleSettings settings) {
        this.handler = handler;
        this.runs = runs;
        this.progress = progress;
        this.shutdown = shutdown;
        this.printer = printer;
        this.settings = settings;
    }

    public int run(ConsoleArguments args) {
        IngestionTrigger trigger = args.scheduled() ? IngestionTrigger.SCHEDULED : IngestionTrigger.MANUAL;
        progress.setOutput(args.output());
        if (args.output() != Output.QUIET) {
            printHeader(args, trigger);
        }

        shutdown.runStarting();
        try {
            Result<IngestionRunView> result =
                    handler.handle(new IngestContentSourcesCommand(trigger, args.sourceId(), null), shutdown);
            int code = ExitCodes.of(result, shutdown.wasCancelled());
            if (result.isFailure()) {
                printNotStarted(result);
            } else {
                printSummary(result.getValue(), code);
            }
            return code;
        } finally {
            shutdown.runEnded();
        }
    }

    private void printHeader(ConsoleArguments args, IngestionTrigger trigger) {
        printer.line(printer.bold("jLearning ingestion") + " · " + printer.now());
        printer.line("  Database   " + ConsolePrinter.maskUri(settings.mongoUri()));
        printer.line("  Scope      " + (args.sourceId() == null
                ? "all active, ingestion-enabled sources"
                : "source " + args.sourceId()));
        printer.line("  Trigger    " + trigger);
        printer.line("  Log file   " + settings.logFile());
        printer.line("");
    }

    private void printNotStarted(Result<IngestionRunView> result) {
        String why = String.join(" ", result.getMessages());
        if (!result.getValidationErrors().isEmpty()) {
            why = result.getValidationErrors().get(0).message();
        }
        printer.error("Ingestion did not start: " + why);
        if (result.getErrorType() == ErrorType.CONFLICT) {
            runningNow().ifPresent(r -> printer.error("  Run " + r.id() + " (" + r.trigger() + ") has been running since "
                    + ConsolePrinter.dateTime(r.startedAt()) + ". Watch it in the portal or with: status"));
        }
        printer.line("Exit code " + ExitCodes.of(result, false) + " ("
                + ExitCodes.describe(ExitCodes.of(result, false)) + ")");
    }

    private Optional<IngestionRunSummary> runningNow() {
        try {
            Result<PageResult<IngestionRunSummary>> page = runs.handle(new GetIngestionRunsQuery(0, 5));
            if (page.isSuccess()) {
                return page.getValue().items().stream().filter(r -> r.status() == RunStatus.RUNNING).findFirst();
            }
        } catch (RuntimeException ignored) {
            // Only a hint; the main message is already printed.
        }
        return Optional.empty();
    }

    void printSummary(IngestionRunView run, int code) {
        RunTotals t = run.totals();
        long millis = run.finishedAt() == null ? 0 : Duration.between(run.startedAt(), run.finishedAt()).toMillis();
        Mark mark = switch (run.status()) {
            case SUCCEEDED -> Mark.OK;
            case PARTIALLY_FAILED -> Mark.WARN;
            default -> Mark.FAIL;
        };

        printer.line("");
        printer.line(printer.mark(mark) + " " + printer.bold("Run " + run.id() + " " + run.status())
                + " in " + ConsolePrinter.duration(millis));
        String sources = t.sourcesProcessed() + " processed · " + t.sourcesFailed() + " failed";
        if (progress.skippedSources() > 0) {
            sources += " · " + progress.skippedSources() + " skipped (paused or deactivated during the run)";
        }
        printer.line("  Sources    " + sources);
        printer.line("  Items      " + t.added() + " added · " + t.updated() + " updated · " + t.skipped()
                + " skipped · " + t.failed() + " failed");
        if (run.failureReason() != null) {
            printer.line("  Reason     " + run.failureReason());
        }
        List<String> failures = failures(run.sourceResults());
        for (int i = 0; i < failures.size(); i++) {
            printer.line((i == 0 ? "  Failures   " : "             ") + failures.get(i));
        }
        printer.line("  Details    portal: Admin › Ingestion › Runs, run " + run.id());
        printer.line("             log file: " + settings.logFile());
        printer.line("Exit code " + code + " (" + ExitCodes.describe(code) + ")");
    }

    static List<String> failures(List<SourceRunResult> results) {
        List<String> lines = new ArrayList<>();
        int total = 0;
        for (SourceRunResult r : results) {
            for (String error : r.errors()) {
                total++;
                if (lines.size() < MAX_FAILURE_LINES) {
                    lines.add(r.sourceName() + ": " + error);
                }
            }
        }
        if (total > lines.size()) {
            lines.add("… and " + (total - lines.size()) + " more in the ingestion log");
        }
        return lines;
    }
}
