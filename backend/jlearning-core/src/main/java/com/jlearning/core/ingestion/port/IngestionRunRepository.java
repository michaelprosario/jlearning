package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IngestionRunRepository {

    /** Inserts or replaces the run. */
    IngestionRun save(IngestionRun run);

    Optional<IngestionRun> findById(UUID id);

    /** Runs still marked {@code RUNNING}. */
    List<IngestionRun> findRunning();

    /** Run history, newest first, without per-source results (ADM-03). */
    PageResult<IngestionRunSummary> findSummaries(PageRequest page);
}
