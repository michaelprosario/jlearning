package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

public class GetIngestionRunsHandler {

    private final IngestionRunRepository runs;

    public GetIngestionRunsHandler(IngestionRunRepository runs) {
        this.runs = runs;
    }

    public Result<PageResult<IngestionRunSummary>> handle(GetIngestionRunsQuery query) {
        GetIngestionRunsQuery q = query == null ? new GetIngestionRunsQuery(null, null) : query;
        return Result.ok(runs.findSummaries(PageRequest.of(q.page(), q.pageSize())));
    }
}
