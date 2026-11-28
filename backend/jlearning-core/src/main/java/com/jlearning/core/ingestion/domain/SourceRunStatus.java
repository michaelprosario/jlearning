package com.jlearning.core.ingestion.domain;

/** How one source fared in a run. {@code NOT_MODIFIED} means the feed answered HTTP 304. */
public enum SourceRunStatus {
    SUCCEEDED,
    NOT_MODIFIED,
    FAILED
}
