package com.jlearning.console;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;

/** Reads the command line, runs the chosen command and keeps its exit code for {@code main}. */
public class ConsoleRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(ConsoleRunner.class);

    private final IngestCommand ingest;
    private final StatusCommand status;
    private final EmbedCommand embed;
    private final ConsolePrinter printer;
    private final String logFile;
    private int exitCode = ExitCodes.OK;

    public ConsoleRunner(IngestCommand ingest, StatusCommand status, EmbedCommand embed, ConsolePrinter printer,
                         String logFile) {
        this.ingest = ingest;
        this.status = status;
        this.embed = embed;
        this.printer = printer;
        this.logFile = logFile;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        exitCode = execute(arguments.getSourceArgs());
    }

    int execute(String[] args) {
        ConsoleArguments parsed;
        try {
            parsed = ConsoleArguments.parse(args);
        } catch (ConsoleArguments.UsageException e) {
            printer.error(e.getMessage());
            printer.error("");
            printer.error(ConsoleArguments.USAGE);
            return ExitCodes.USAGE;
        }
        try {
            return switch (parsed.command()) {
                case HELP -> {
                    printer.line(ConsoleArguments.USAGE);
                    yield ExitCodes.OK;
                }
                case STATUS -> status.run(parsed);
                case INGEST -> ingest.run(parsed);
                case EMBED -> embed.run(parsed);
            };
        } catch (RuntimeException e) {
            log.error("Ingestion console failed", e);
            printer.error("Ingestion console failed: " + e.getMessage());
            printer.error("Details are in " + logFile);
            return ExitCodes.FAILED;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
