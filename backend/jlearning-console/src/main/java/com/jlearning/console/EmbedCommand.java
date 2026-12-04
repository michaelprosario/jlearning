package com.jlearning.console;

import com.jlearning.console.ConsolePrinter.Mark;
import com.jlearning.core.embedding.domain.EmbeddingFailure;
import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingScope;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;

/**
 * {@code embed [--all]} (ADM-06, docs/semanticSearch.md §8.3): creates missing content item embeddings
 * in the foreground, then exits. Without {@code --all} it embeds the items waiting for one; with it, it
 * checks every item. Items that already have a current embedding are never embedded again.
 */
public class EmbedCommand {

    static final int MAX_FAILURE_LINES = 10;

    private final ContentEmbedder embedder;
    private final GracefulShutdown shutdown;
    private final ConsolePrinter printer;

    public EmbedCommand(ContentEmbedder embedder, GracefulShutdown shutdown, ConsolePrinter printer) {
        this.embedder = embedder;
        this.shutdown = shutdown;
        this.printer = printer;
    }

    public int run(ConsoleArguments args) {
        boolean quiet = args.output() == ConsoleArguments.Output.QUIET;
        EmbeddingScope scope = args.all() ? EmbeddingScope.ALL : EmbeddingScope.PENDING;
        Result<ContentEmbedder.StartedPass> started = embedder.start();
        if (started.isFailure()) {
            printer.error(String.join(" ", started.getMessages()));
            return started.getErrorType() == ErrorType.CONFLICT ? ExitCodes.ALREADY_RUNNING
                    : started.getErrorType() == ErrorType.UNAVAILABLE ? ExitCodes.EMBEDDINGS_DISABLED
                    : ExitCodes.FAILED;
        }
        if (!quiet) {
            printer.event(printer.mark(Mark.START) + " Embedding with " + printer.bold(embedder.model()) + ": "
                    + (scope == EmbeddingScope.ALL ? "checking every content item"
                    : embedder.pendingCount() + " items waiting for an embedding"));
        }
        shutdown.runStarting();
        try {
            int[] failuresShown = {0};
            EmbeddingRunResult result = embedder.execute(started.getValue(), scope, Integer.MAX_VALUE, shutdown,
                    new ContentEmbedder.Listener() {
                        @Override
                        public void itemFailed(EmbeddingFailure failure) {
                            if (failuresShown[0]++ < MAX_FAILURE_LINES) {
                                printer.line("    " + printer.mark(Mark.FAIL) + " \"" + failure.item().getTitle()
                                        + "\": " + failure.reason());
                            }
                        }

                        @Override
                        public void batchFinished(EmbeddingRunResult soFar) {
                            if (!quiet) {
                                printer.event(printer.dim("  " + soFar.checked() + " checked, " + soFar.embedded()
                                        + " embedded, " + soFar.failed() + " failed"));
                            }
                        }
                    });
            printer.line(describe(printer, result));
            if (result.skippedReason() == EmbeddingSkipReason.CANCELLED) {
                return ExitCodes.CANCELLED;
            }
            return result.failed() > 0 ? ExitCodes.PARTIALLY_FAILED : ExitCodes.OK;
        } finally {
            shutdown.runEnded();
        }
    }

    /** One summary line, also used for an ingestion run's embedding phase. */
    static String describe(ConsolePrinter printer, EmbeddingRunResult r) {
        if (r.skippedReason() == EmbeddingSkipReason.DISABLED) {
            return printer.mark(Mark.SKIP) + " Embeddings: turned off (EMBEDDING_ENABLED=false)";
        }
        if (r.skippedReason() == EmbeddingSkipReason.LOCK_HELD) {
            return printer.mark(Mark.SKIP) + " Embeddings: skipped, another embedding pass is running";
        }
        Mark mark = r.failed() > 0 || r.skippedReason() != null ? Mark.WARN : Mark.OK;
        return printer.mark(mark) + String.format(" Embeddings: %,d embedded, %,d already current, %,d failed (%s, %s)%s",
                r.embedded(), r.alreadyEmbedded(), r.failed(), r.model(), ConsolePrinter.duration(r.durationMs()),
                r.skippedReason() == null ? "" : " - " + r.skippedReason().name().toLowerCase().replace('_', ' '));
    }
}
