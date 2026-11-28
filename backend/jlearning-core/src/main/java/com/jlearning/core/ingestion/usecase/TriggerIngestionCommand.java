package com.jlearning.core.ingestion.usecase;

import java.util.UUID;

/**
 * ADM-03 "Run now": start ingestion for one source, or for every active source when {@code sourceId}
 * is null. {@code triggeredBy} is the signed-in admin, filled in by the API from the access token.
 */
public record TriggerIngestionCommand(UUID sourceId, UUID triggeredBy) {
}
