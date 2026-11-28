package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionRun;

/** Port told about every finished run, for logging and metrics (ING-01). */
@FunctionalInterface
public interface IngestionObserver {

    IngestionObserver NONE = run -> { };

    void runFinished(IngestionRun run);
}
