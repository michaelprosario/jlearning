package com.jlearning.core.ingestion.domain;

/** Whether a run ingested one source or every active source (ADM-05 filter). */
public enum RunScope {
    SINGLE_SOURCE,
    ALL_SOURCES
}
