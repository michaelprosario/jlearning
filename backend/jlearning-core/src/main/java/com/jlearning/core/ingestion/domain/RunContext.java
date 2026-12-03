package com.jlearning.core.ingestion.domain;

import java.util.Objects;
import java.util.UUID;

/** What every ingestion log entry of one run shares (ADM-05). */
public record RunContext(UUID runId, IngestionTrigger trigger, RunScope runScope) {

    public RunContext {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(trigger, "trigger");
        Objects.requireNonNull(runScope, "runScope");
    }

    public static RunContext of(IngestionRun run) {
        return new RunContext(run.getId(), run.getTrigger(),
                run.getScopeSourceId() == null ? RunScope.ALL_SOURCES : RunScope.SINGLE_SOURCE);
    }
}
