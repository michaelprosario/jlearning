package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.port.CancellationSignal;
import com.jlearning.core.shared.Result;

/** ING-01: runs ingestion synchronously. Fails with a conflict when another run is in progress. */
public class IngestContentSourcesHandler {

    private final IngestionRunner runner;

    public IngestContentSourcesHandler(IngestionRunner runner) {
        this.runner = runner;
    }

    public Result<IngestionRunView> handle(IngestContentSourcesCommand command) {
        return handle(command, CancellationSignal.NONE);
    }

    /** As {@link #handle(IngestContentSourcesCommand)}; the run stops between sources once {@code cancellation} is set. */
    public Result<IngestionRunView> handle(IngestContentSourcesCommand command, CancellationSignal cancellation) {
        if (command == null) {
            return Result.invalid("trigger", "Trigger is required.");
        }
        Result<IngestionRunner.StartedRun> started =
                runner.start(command.trigger(), command.sourceId(), command.triggeredBy());
        if (started.isFailure()) {
            return started.castFailure();
        }
        return Result.ok(IngestionRunView.from(runner.execute(started.getValue(), cancellation)));
    }
}
