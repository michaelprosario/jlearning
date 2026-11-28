package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.port.NewSourceIngestion;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.BackgroundTasks;

import java.util.UUID;

/**
 * Starts a run on the caller's thread (so "already running" is reported straight away) and executes
 * it in the background. Also starts the first ingestion of a newly added source (ADM-03).
 */
public class BackgroundIngestion implements NewSourceIngestion {

    private final IngestionRunner runner;
    private final BackgroundTasks tasks;

    public BackgroundIngestion(IngestionRunner runner, BackgroundTasks tasks) {
        this.runner = runner;
        this.tasks = tasks;
    }

    /**
     * A snapshot of the run as it started ({@code RUNNING}). It is taken before the background work
     * begins, so the caller never reads the run while another thread is changing it.
     */
    public Result<IngestionRunView> start(IngestionTrigger trigger, UUID sourceId, UUID triggeredBy) {
        Result<IngestionRunner.StartedRun> started = runner.start(trigger, sourceId, triggeredBy);
        if (started.isFailure()) {
            return started.castFailure();
        }
        IngestionRunner.StartedRun run = started.getValue();
        IngestionRunView snapshot = IngestionRunView.from(run.run());
        try {
            tasks.submit(() -> runner.execute(run));
        } catch (RuntimeException e) {
            runner.abandon(run, "The run could not be scheduled: " + SourceIngester.describe(e));
            return Result.failure(ErrorType.UNEXPECTED, "Ingestion could not be started. Please try again.");
        }
        return Result.ok(snapshot);
    }

    @Override
    public Outcome requestFirstIngestion(UUID sourceId) {
        Result<IngestionRunView> result = start(IngestionTrigger.SOURCE_ADDED, sourceId, null);
        if (result.isSuccess()) {
            return Outcome.STARTED;
        }
        return result.getErrorType() == ErrorType.CONFLICT ? Outcome.ALREADY_RUNNING : Outcome.NOT_STARTED;
    }
}
