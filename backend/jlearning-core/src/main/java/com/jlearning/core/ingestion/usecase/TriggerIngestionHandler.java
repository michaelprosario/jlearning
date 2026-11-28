package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.shared.Result;

/**
 * ADM-03: starts a manual run and returns at once with the {@code RUNNING} run; the work happens in
 * the background. A second request while a run is in progress fails with "Ingestion already running".
 */
public class TriggerIngestionHandler {

    private final BackgroundIngestion ingestion;

    public TriggerIngestionHandler(BackgroundIngestion ingestion) {
        this.ingestion = ingestion;
    }

    public Result<IngestionRunView> handle(TriggerIngestionCommand command) {
        TriggerIngestionCommand c = command == null ? new TriggerIngestionCommand(null, null) : command;
        Result<IngestionRunView> started = ingestion.start(IngestionTrigger.MANUAL, c.sourceId(), c.triggeredBy());
        if (started.isFailure()) {
            return started.castFailure();
        }
        String message = c.sourceId() == null
                ? "Ingestion started for all active sources."
                : "Ingestion started for " + started.getValue().scopeSourceName() + ".";
        return Result.ok(started.getValue(), message);
    }
}
