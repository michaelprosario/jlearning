package com.jlearning.console;

import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import com.jlearning.core.shared.Result;

/** Process exit codes, so a scheduler can tell outcomes apart (docs/ingestionConsoleApp.md §7). */
public final class ExitCodes {

    public static final int OK = 0;
    public static final int FAILED = 1;
    public static final int USAGE = 2;
    public static final int PARTIALLY_FAILED = 3;
    public static final int ALREADY_RUNNING = 4;
    public static final int SOURCE_NOT_INGESTIBLE = 5;
    public static final int EMBEDDINGS_DISABLED = 6;
    public static final int CANCELLED = 130;

    private ExitCodes() {
    }

    /** @param cancelled whether the operator asked the run to stop (Ctrl-C or SIGTERM) */
    public static int of(Result<IngestionRunView> result, boolean cancelled) {
        if (result == null) {
            return FAILED;
        }
        if (result.isFailure()) {
            return switch (result.getErrorType()) {
                case CONFLICT -> ALREADY_RUNNING;
                case NOT_FOUND, VALIDATION -> SOURCE_NOT_INGESTIBLE;
                default -> FAILED;
            };
        }
        RunStatus status = result.getValue().status();
        if (cancelled && status != RunStatus.SUCCEEDED && status != RunStatus.PARTIALLY_FAILED) {
            return CANCELLED;
        }
        return switch (status) {
            case SUCCEEDED -> OK;
            case PARTIALLY_FAILED -> PARTIALLY_FAILED;
            case FAILED, RUNNING -> FAILED;
        };
    }

    public static String describe(int code) {
        return switch (code) {
            case OK -> "ok";
            case FAILED -> "failed";
            case USAGE -> "usage error";
            case PARTIALLY_FAILED -> "partially failed";
            case ALREADY_RUNNING -> "already running";
            case SOURCE_NOT_INGESTIBLE -> "source not found or not ingestible";
            case EMBEDDINGS_DISABLED -> "embeddings turned off";
            case CANCELLED -> "cancelled";
            default -> "unknown";
        };
    }
}
