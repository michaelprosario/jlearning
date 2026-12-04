package com.jlearning.core.embedding.usecase;

import com.jlearning.core.embedding.domain.EmbeddingScope;
import com.jlearning.core.ingestion.port.CancellationSignal;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.BackgroundTasks;

/**
 * ADM-06: starts an embedding pass and returns at once; the work runs in the background. Fails with
 * {@code UNAVAILABLE} when embeddings are off, and {@code CONFLICT} when a pass is already running.
 * Progress shows as the pending count falling (see {@link GetEmbeddingStatusHandler}).
 */
public class PopulateEmbeddingsHandler {

    private final ContentEmbedder embedder;
    private final BackgroundTasks tasks;

    public PopulateEmbeddingsHandler(ContentEmbedder embedder, BackgroundTasks tasks) {
        this.embedder = embedder;
        this.tasks = tasks;
    }

    public Result<PopulateEmbeddingsStarted> handle(PopulateEmbeddingsCommand command) {
        EmbeddingScope scope = command == null || command.scope() == null ? EmbeddingScope.PENDING : command.scope();
        Result<ContentEmbedder.StartedPass> started = embedder.start();
        if (started.isFailure()) {
            return started.castFailure();
        }
        ContentEmbedder.StartedPass pass = started.getValue();
        long pending = embedder.pendingCount();
        try {
            tasks.submit(() -> embedder.execute(pass, scope, Integer.MAX_VALUE, CancellationSignal.NONE,
                    ContentEmbedder.Listener.NONE));
        } catch (RuntimeException e) {
            embedder.release(pass);
            return Result.failure(ErrorType.UNEXPECTED, "Embedding could not be started. Please try again.");
        }
        String message = scope == EmbeddingScope.ALL
                ? "Checking every content item for an embedding."
                : "Embedding " + pending + " pending content items.";
        return Result.ok(new PopulateEmbeddingsStarted(scope, embedder.model(), pending), message);
    }
}
