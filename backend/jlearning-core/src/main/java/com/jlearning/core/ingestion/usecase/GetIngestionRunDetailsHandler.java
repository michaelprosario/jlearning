package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.Result;

public class GetIngestionRunDetailsHandler {

    private final IngestionRunRepository runs;
    private final IngestionLogRepository log;

    public GetIngestionRunDetailsHandler(IngestionRunRepository runs) {
        this(runs, IngestionLogRepository.NONE);
    }

    public GetIngestionRunDetailsHandler(IngestionRunRepository runs, IngestionLogRepository log) {
        this.runs = runs;
        this.log = log == null ? IngestionLogRepository.NONE : log;
    }

    public Result<IngestionRunView> handle(GetIngestionRunDetailsQuery query) {
        if (query == null || query.runId() == null) {
            return Result.invalid("runId", "Run ID is required.");
        }
        return runs.findById(query.runId())
                .map(run -> Result.ok(IngestionRunView.from(run, itemLogAvailable(run))))
                .orElseGet(() -> Result.notFound("Ingestion run not found."));
    }

    /** A running run is still writing its log, so the lookup is skipped (ADM-05). */
    private boolean itemLogAvailable(IngestionRun run) {
        return run.isRunning() || log.existsForRun(run.getId());
    }
}
