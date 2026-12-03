package com.jlearning.core.ingestion.port;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.List;
import java.util.UUID;

/** Port for the ingestion log (ADM-05). Entries are append-only and expire after the retention period. */
public interface IngestionLogRepository {

    /** Stores nothing and finds nothing; used when the ingestion log is turned off. */
    IngestionLogRepository NONE = new IngestionLogRepository() {
        @Override
        public void appendAll(List<IngestionLogEntry> entries) {
        }

        @Override
        public PageResult<IngestionLogEntry> search(IngestionLogFilter filter, PageRequest page) {
            return new PageResult<>(List.of(), page.page(), page.pageSize(), 0);
        }

        @Override
        public boolean existsForRun(UUID runId) {
            return false;
        }
    };

    /** Inserts the entries in one batch. Never updates. */
    void appendAll(List<IngestionLogEntry> entries);

    /** One page of matching entries, newest first ({@code occurredAt} descending, then {@code id}). */
    PageResult<IngestionLogEntry> search(IngestionLogFilter filter, PageRequest page);

    /** True when at least one entry is stored for the run. */
    boolean existsForRun(UUID runId);
}
