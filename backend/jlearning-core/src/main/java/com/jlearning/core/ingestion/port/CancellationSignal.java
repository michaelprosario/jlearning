package com.jlearning.core.ingestion.port;

/**
 * Asks a run in progress to stop. The runner checks it between sources, never in the middle of one,
 * so a source's items and health stay consistent. Used by the console app on Ctrl-C or SIGTERM.
 */
@FunctionalInterface
public interface CancellationSignal {

    CancellationSignal NONE = () -> false;

    boolean isCancellationRequested();
}
