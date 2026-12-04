package com.jlearning.console;

import com.jlearning.console.ConsoleArguments.Output;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunContext;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** What an admin sees: progress lines, the summary, and plain vs. terminal formatting. */
class ConsoleOutputTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:15:04Z");

    private ByteArrayOutputStream out;
    private ConsolePrinter plain;
    private IngestionRun run;
    private ContentSource source;

    @BeforeEach
    void setUp() {
        out = new ByteArrayOutputStream();
        plain = printer(false);
        run = IngestionRun.start(UUID.randomUUID(), IngestionTrigger.MANUAL, null, null, null, NOW);
        source = ContentSource.create(UUID.randomUUID(), "Inside Java", null, SourceType.ATOM,
                new FeedLocator("https://example.com/f", "https://example.com/f"), true, NOW);
    }

    private ConsolePrinter printer(boolean fancy) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new ConsolePrinter(stream, stream, () -> NOW, fancy);
    }

    private List<String> lines() {
        return List.of(out.toString(StandardCharsets.UTF_8).split("\\R"));
    }

    private ConsoleProgressObserver observer(ConsolePrinter printer, Output output) {
        ConsoleProgressObserver o = new ConsoleProgressObserver(printer, null);
        o.setOutput(output);
        return o;
    }

    private SourceRunResult ok(int added, int updated, int skipped, int failed) {
        return new SourceRunResult(source.getId(), source.getName(), SourceRunStatus.SUCCEEDED, added, updated, skipped,
                failed, List.of(), 1800);
    }

    @Test
    void eachSourceGetsAStartAndAResultLineWithItsPosition() {
        ConsoleProgressObserver o = observer(plain, Output.NORMAL);

        o.runStarted(run, 12);
        o.sourceStarted(run, source, 3, 12);
        o.sourceFinished(run, ok(3, 1, 41, 0), 3, 12);

        assertThat(lines()).containsExactly(
                "02:15:04  Run " + run.getId() + " started: 12 sources to ingest",
                "02:15:04  [ 3/12] > Inside Java (ATOM)",
                "02:15:04  [ 3/12] OK Inside Java · +3 added · 1 updated · 41 skipped · 1.8s");
    }

    @Test
    void failuresAreShownWithTheirReason() {
        ConsoleProgressObserver o = observer(plain, Output.NORMAL);
        RunContext context = RunContext.of(run);

        o.entriesProduced(List.of(
                IngestionLogEntry.itemFailed(UUID.randomUUID(), context, source, null, "ep41", "Ep. 41",
                        FailureStage.PARSE, "missing enclosure URL", NOW),
                IngestionLogEntry.added(UUID.randomUUID(), context, source, UUID.randomUUID(), "ep42", "Ep. 42", NOW)));
        o.sourceFinished(run, ok(1, 0, 0, 1), 1, 1);
        o.sourceFinished(run, SourceRunResult.failed(source.getId(), "Inside Java", "HTTP 503 after 3 attempts", 51200),
                1, 1);
        o.sourceFinished(run, SourceRunResult.notModified(source.getId(), "Inside Java", 400), 1, 1);

        assertThat(lines()).containsExactly(
                "            FAIL item \"Ep. 41\": missing enclosure URL",
                "02:15:04  [1/1] WARN Inside Java · +1 added · 1 item failed · 1.8s",
                "02:15:04  [1/1] FAIL Inside Java · FAILED: HTTP 503 after 3 attempts · 51.2s",
                "02:15:04  [1/1] 304 Inside Java · not modified (304) · 400ms");
    }

    @Test
    void verboseAlsoListsAddedAndUpdatedItems() {
        ConsoleProgressObserver o = observer(plain, Output.VERBOSE);
        RunContext context = RunContext.of(run);

        o.entriesProduced(List.of(
                IngestionLogEntry.added(UUID.randomUUID(), context, source, UUID.randomUUID(), "a", "Ep. 1", NOW),
                IngestionLogEntry.updated(UUID.randomUUID(), context, source, UUID.randomUUID(), "b", "Ep. 2", NOW)));

        assertThat(lines()).containsExactly("            + added \"Ep. 1\"", "            ~ updated \"Ep. 2\"");
    }

    @Test
    void quietPrintsNoProgress() {
        ConsoleProgressObserver o = observer(plain, Output.QUIET);

        o.runStarted(run, 2);
        o.sourceStarted(run, source, 1, 2);
        o.sourceFinished(run, ok(1, 0, 0, 0), 1, 2);
        o.sourceSkipped(run, UUID.randomUUID(), 2, 2);

        assertThat(out.size()).isZero();
        assertThat(o.skippedSources()).isEqualTo(1);
    }

    @Test
    void terminalOutputUsesSymbolsAndColour() {
        ConsoleProgressObserver o = observer(printer(true), Output.NORMAL);

        o.sourceFinished(run, ok(1, 0, 0, 0), 1, 1);

        assertThat(out.toString(StandardCharsets.UTF_8)).contains("✔").contains("\u001b[");
    }

    @Test
    void theSummaryShowsTotalsFailuresAndTheExitCode() {
        List<SourceRunResult> results = new ArrayList<>();
        results.add(new SourceRunResult(UUID.randomUUID(), "Kotlin Weekly", SourceRunStatus.SUCCEEDED, 14, 6, 388, 2,
                List.of("item \"Ep. 41\": missing enclosure URL"), 1000));
        results.add(SourceRunResult.failed(UUID.randomUUID(), "Inside Java", "HTTP 503", 1000));
        IngestionRunView view = new IngestionRunView(run.getId(), IngestionTrigger.SCHEDULED, null, null, null,
                RunStatus.PARTIALLY_FAILED, NOW, NOW.plusSeconds(156),
                com.jlearning.core.ingestion.domain.RunTotals.of(results), null, results, true, null);
        IngestCommand command = new IngestCommand(null, null, observer(plain, Output.NORMAL), null, plain,
                new IngestCommand.ConsoleSettings("mongodb://admin:secret@db.example.net/jlearning", "ingest.log"));

        command.printSummary(view, 3);

        assertThat(lines()).contains(
                "WARN Run " + run.getId() + " PARTIALLY_FAILED in 2m 36s",
                "  Sources    2 processed · 1 failed",
                "  Items      14 added · 6 updated · 388 skipped · 2 failed",
                "  Failures   Kotlin Weekly: item \"Ep. 41\": missing enclosure URL",
                "             Inside Java: HTTP 503",
                "             log file: ingest.log",
                "Exit code 3 (partially failed)");
    }

    @Test
    void longFailureListsAreCut() {
        List<SourceRunResult> results = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            results.add(SourceRunResult.failed(UUID.randomUUID(), "S" + i, "HTTP 500", 1));
        }

        List<String> lines = IngestCommand.failures(results);

        assertThat(lines).hasSize(IngestCommand.MAX_FAILURE_LINES + 1);
        assertThat(lines).last().isEqualTo("… and 2 more in the ingestion log");
    }

    @Test
    void helpersFormatDurationsPositionsAndHideCredentials() {
        assertThat(ConsolePrinter.duration(850)).isEqualTo("850ms");
        assertThat(ConsolePrinter.duration(1800)).isEqualTo("1.8s");
        assertThat(ConsolePrinter.duration(156_000)).isEqualTo("2m 36s");
        assertThat(ConsolePrinter.duration(3_900_000)).isEqualTo("1h 05m");
        assertThat(ConsoleProgressObserver.position(3, 12)).isEqualTo("[ 3/12]");
        assertThat(ConsolePrinter.maskUri("mongodb+srv://admin:s3cret@cluster0.example.net/jlearning"))
                .isEqualTo("mongodb+srv://***@cluster0.example.net/jlearning");
        assertThat(ConsolePrinter.maskUri("mongodb://localhost:27017/jlearning"))
                .isEqualTo("mongodb://localhost:27017/jlearning");
        assertThat(ConsolePrinter.maskUri(null)).isEqualTo("(not set)");
    }
}
