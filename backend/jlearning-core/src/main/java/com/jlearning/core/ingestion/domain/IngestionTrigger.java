package com.jlearning.core.ingestion.domain;

/** What started an ingestion run. */
public enum IngestionTrigger {
    /** The daily job (ING-01). */
    SCHEDULED,
    /** An admin pressed "Run now" (ADM-03). */
    MANUAL,
    /** A source was just added (ADM-03). */
    SOURCE_ADDED
}
