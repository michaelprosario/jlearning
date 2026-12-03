package com.jlearning.console;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The console's command line (docs/ingestionConsoleApp.md §6.3).
 * <pre>
 *   [ingest] [--source=&lt;uuid&gt;] [--trigger=scheduled|manual] [--quiet | --verbose]
 *   status [--limit=N]
 *   --help
 * </pre>
 * Options with a dot in the name ({@code --logging.file.name=…}, {@code --jlearning.ingestion.…}) are
 * Spring properties: Spring reads them and this parser ignores them.
 */
public record ConsoleArguments(Command command, UUID sourceId, boolean scheduled, Output output, int limit) {

    public enum Command { INGEST, STATUS, HELP }

    public enum Output { NORMAL, QUIET, VERBOSE }

    public static final int DEFAULT_LIMIT = 5;

    public static final String USAGE = """
            Usage: java -jar jlearning-ingest.jar [ingest] [options]
                   java -jar jlearning-ingest.jar status [--limit=N]

            Runs one ingestion pass over every active, ingestion-enabled content source, then exits.

            Options:
              --source=<uuid>              ingest one source only
              --trigger=scheduled|manual   trigger recorded on the run (default: manual)
              --quiet                      print only the summary and errors
              --verbose                    also print added and updated items, and framework logs
              --limit=N                    status: how many recent runs to show (default 5)
              --help                       show this help

            Environment: MONGODB_URI (required in production), INGEST_LOG_FILE (default logs/ingestion-console.log)
            Exit codes: 0 ok, 1 failed, 2 usage error, 3 partially failed, 4 already running,
                        5 source not found or not ingestible, 130 cancelled
            """;

    /** Thrown for a command line we can't understand; maps to exit code 2. */
    public static class UsageException extends RuntimeException {
        public UsageException(String message) {
            super(message);
        }
    }

    public static ConsoleArguments parse(String... args) {
        Command command = null;
        UUID sourceId = null;
        boolean scheduled = false;
        boolean quiet = false;
        boolean verbose = false;
        Integer limit = null;
        List<String> positional = new ArrayList<>();

        for (String arg : args == null ? new String[0] : args) {
            if (!arg.startsWith("--")) {
                positional.add(arg);
                continue;
            }
            String name = arg.substring(2);
            String value = null;
            int eq = name.indexOf('=');
            if (eq >= 0) {
                value = name.substring(eq + 1);
                name = name.substring(0, eq);
            }
            if (name.contains(".")) {
                continue; // a Spring property
            }
            switch (name) {
                case "help" -> command = Command.HELP;
                case "quiet" -> quiet = true;
                case "verbose" -> verbose = true;
                case "source" -> sourceId = uuid(required(name, value));
                case "trigger" -> scheduled = trigger(required(name, value));
                case "limit" -> limit = positive(name, required(name, value));
                default -> throw new UsageException("Unknown option --" + name + ".");
            }
        }

        if (command == null) {
            if (positional.size() > 1) {
                throw new UsageException("Unexpected argument '" + positional.get(1) + "'.");
            }
            String verb = positional.isEmpty() ? "ingest" : positional.get(0).toLowerCase(Locale.ROOT);
            command = switch (verb) {
                case "ingest" -> Command.INGEST;
                case "status" -> Command.STATUS;
                case "help" -> Command.HELP;
                default -> throw new UsageException("Unknown command '" + positional.get(0) + "'.");
            };
        }
        if (quiet && verbose) {
            throw new UsageException("Use either --quiet or --verbose, not both.");
        }
        if (command == Command.STATUS && sourceId != null) {
            throw new UsageException("--source can't be used with status.");
        }
        Output output = quiet ? Output.QUIET : verbose ? Output.VERBOSE : Output.NORMAL;
        return new ConsoleArguments(command, sourceId, scheduled, output, limit == null ? DEFAULT_LIMIT : limit);
    }

    private static String required(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new UsageException("--" + name + " needs a value, as in --" + name + "=<value>.");
        }
        return value.trim();
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new UsageException("--source must be a content source ID (a UUID), not '" + value + "'.");
        }
    }

    private static boolean trigger(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "scheduled" -> true;
            case "manual" -> false;
            default -> throw new UsageException("--trigger must be 'scheduled' or 'manual', not '" + value + "'.");
        };
    }

    private static int positive(String name, String value) {
        try {
            int n = Integer.parseInt(value);
            if (n > 0) {
                return n;
            }
        } catch (NumberFormatException ignored) {
            // reported below
        }
        throw new UsageException("--" + name + " must be a positive number, not '" + value + "'.");
    }
}
