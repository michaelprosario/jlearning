package com.jlearning.core.ingestion.domain;

import java.util.Set;

/** Where ingestion failed, for an {@code ITEM_FAILED} or {@code SOURCE_FAILED} log entry (ADM-05). */
public enum FailureStage {
    /** The feed could not be fetched or parsed at all (network, HTTP status, malformed XML, SSRF block, timeout). */
    FETCH,
    /** One entry in the feed could not be read (e.g. no usable ID). */
    PARSE,
    /** The item could not be saved. */
    SAVE,
    /** The item was changed by another process while it was being saved; it is retried next run. */
    SAVE_CONFLICT,
    /** The item was saved but could not be embedded (ING-05); it is retried next run. */
    EMBED,
    /** An unexpected exception escaped the ingester for this source. */
    UNEXPECTED;

    static final Set<FailureStage> ITEM_STAGES = Set.of(PARSE, SAVE, SAVE_CONFLICT, EMBED);
    static final Set<FailureStage> SOURCE_STAGES = Set.of(FETCH, UNEXPECTED);
}
