package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Filters for the ingestion log (ADM-05). Every field is optional; an empty {@code outcomes} means
 * every outcome. {@code from} is inclusive and {@code to} is exclusive.
 */
public record IngestionLogFilter(UUID runId, UUID sourceId, Set<IngestionLogOutcome> outcomes,
                                 IngestionTrigger trigger, RunScope runScope, Instant from, Instant to) {

    public static final IngestionLogFilter NONE = new IngestionLogFilter(null, null, null, null, null, null, null);

    public IngestionLogFilter {
        outcomes = outcomes == null ? Set.of() : Set.copyOf(outcomes);
    }
}
