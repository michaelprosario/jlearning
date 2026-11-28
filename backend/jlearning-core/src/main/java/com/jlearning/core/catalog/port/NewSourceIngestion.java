package com.jlearning.core.catalog.port;

import java.util.UUID;

/**
 * ADM-03: adding a source starts ingestion for it straight away. Implemented by the ingestion use
 * cases, so the catalog doesn't depend on them.
 */
@FunctionalInterface
public interface NewSourceIngestion {

    /** Does nothing; for wiring where ingestion isn't available. */
    NewSourceIngestion NONE = sourceId -> Outcome.NOT_STARTED;

    Outcome requestFirstIngestion(UUID sourceId);

    enum Outcome {
        STARTED,
        /** Another run holds the ingestion lock. */
        ALREADY_RUNNING,
        NOT_STARTED
    }
}
