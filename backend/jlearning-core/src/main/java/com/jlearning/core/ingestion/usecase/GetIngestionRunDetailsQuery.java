package com.jlearning.core.ingestion.usecase;

import java.util.UUID;

/** ADM-03 run detail: per-source counts and errors. */
public record GetIngestionRunDetailsQuery(UUID runId) {
}
