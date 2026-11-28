package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.Result;

public class GetIngestionRunDetailsHandler {

    private final IngestionRunRepository runs;

    public GetIngestionRunDetailsHandler(IngestionRunRepository runs) {
        this.runs = runs;
    }

    public Result<IngestionRunView> handle(GetIngestionRunDetailsQuery query) {
        if (query == null || query.runId() == null) {
            return Result.invalid("runId", "Run ID is required.");
        }
        return runs.findById(query.runId())
                .map(run -> Result.ok(IngestionRunView.from(run)))
                .orElseGet(() -> Result.notFound("Ingestion run not found."));
    }
}
