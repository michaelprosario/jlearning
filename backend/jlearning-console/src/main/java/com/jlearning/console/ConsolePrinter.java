package com.jlearning.console;

import com.jlearning.core.shared.port.Clock;

import java.io.PrintStream;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Writes the console's output: progress and summary to stdout, problems to stderr. On a terminal
 * it uses colour and symbols; otherwise (cron, a pipe, a log file, or {@code NO_COLOR} set) plain
 * ASCII, so the output reads well wherever it ends up. Times are UTC, like the run history.
 */
public class ConsolePrinter {

    /** A status mark: a symbol for terminals and a word for plain output. */
    public enum Mark {
        START("▶", ">", "36"),
        OK("✔", "OK", "32"),
        NOT_MODIFIED("↺", "304", "2"),
        WARN("⚠", "WARN", "33"),
        FAIL("✖", "FAIL", "31"),
        SKIP("–", "SKIP", "2"),
        WAIT("…", "...", "2");

        private final String symbol;
        private final String ascii;
        private final String ansi;

        Mark(String symbol, String ascii, String ansi) {
            this.symbol = symbol;
            this.ascii = ascii;
            this.ansi = ansi;
        }
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

    private final PrintStream out;
    private final PrintStream err;
    private final Clock clock;
    private final boolean fancy;

    public ConsolePrinter(PrintStream out, PrintStream err, Clock clock, boolean fancy) {
        this.out = out;
        this.err = err;
        this.clock = clock;
        this.fancy = fancy;
    }

    /** Colour and symbols only on an interactive terminal, and only when {@code NO_COLOR} is not set. */
    public static boolean isInteractiveTerminal() {
        String noColor = System.getenv("NO_COLOR");
        return System.console() != null && (noColor == null || noColor.isEmpty());
    }

    /** A line as is. */
    public synchronized void line(String text) {
        out.println(text);
        out.flush();
    }

    /** A line starting with the current time, e.g. {@code 02:15:04  [ 1/12] ✔ …}. */
    public synchronized void event(String text) {
        out.println(TIME.format(clock.now()) + "  " + text);
        out.flush();
    }

    /** To stderr. */
    public synchronized void error(String text) {
        err.println(fancy ? colour("31", text) : text);
        err.flush();
    }

    public String mark(Mark mark) {
        return fancy ? colour(mark.ansi, mark.symbol) : mark.ascii;
    }

    public String bold(String text) {
        return fancy ? "\u001b[1m" + text + "\u001b[0m" : text;
    }

    public String dim(String text) {
        return fancy ? colour("2", text) : text;
    }

    public String now() {
        return DATE_TIME.format(clock.now());
    }

    /** {@code 2026-12-03 02:15:04 UTC}. */
    public static String dateTime(java.time.Instant instant) {
        return DATE_TIME.format(instant);
    }

    public Clock clock() {
        return clock;
    }

    private static String colour(String code, String text) {
        return "\u001b[" + code + "m" + text + "\u001b[0m";
    }

    /** {@code 850ms}, {@code 1.8s}, {@code 2m 36s}, {@code 1h 05m}. */
    public static String duration(long millis) {
        Duration d = Duration.ofMillis(Math.max(0, millis));
        if (d.toSeconds() < 1) {
            return d.toMillis() + "ms";
        }
        if (d.toSeconds() < 60) {
            return String.format(java.util.Locale.ROOT, "%.1fs", d.toMillis() / 1000.0);
        }
        if (d.toHours() < 1) {
            return d.toMinutes() + "m " + String.format("%02d", d.toSecondsPart()) + "s";
        }
        return d.toHours() + "h " + String.format("%02d", d.toMinutesPart()) + "m";
    }

    /** Hides the user and password in a MongoDB connection string. */
    public static String maskUri(String uri) {
        if (uri == null || uri.isBlank()) {
            return "(not set)";
        }
        return uri.replaceFirst("//[^@/]+@", "//***@");
    }
}
