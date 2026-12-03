package com.jlearning.core.ingestion.domain;

/** What one ingestion log entry records (ADM-05). Unchanged items are not logged. */
public enum IngestionLogOutcome {
    ADDED,
    UPDATED,
    /** One entry in a feed could not be read or saved. */
    ITEM_FAILED,
    /** The whole feed could not be read, so no items were ingested for the source. */
    SOURCE_FAILED
}
