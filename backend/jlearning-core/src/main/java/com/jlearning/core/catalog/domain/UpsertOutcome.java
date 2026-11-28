package com.jlearning.core.catalog.domain;

/** What happened to one feed entry during ingestion (ING-04). */
public enum UpsertOutcome {
    ADDED,
    UPDATED,
    SKIPPED
}
