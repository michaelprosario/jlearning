package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.ingestion.port.IngestionLogFilter;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;

import java.time.Duration;

/** ADM-05: the ingestion log, filtered and paged, newest first. */
public class SearchIngestionLogHandler {

    /** Longest date range allowed when the search isn't narrowed to a run or a source. */
    public static final Duration MAX_UNSCOPED_RANGE = Duration.ofDays(366);

    private final IngestionLogRepository log;

    public SearchIngestionLogHandler(IngestionLogRepository log) {
        this.log = log;
    }

    public Result<PageResult<IngestionLogEntryView>> handle(SearchIngestionLogQuery query) {
        SearchIngestionLogQuery q = query == null
                ? new SearchIngestionLogQuery(null, null, null, null, null, null, null, null, null)
                : query;
        if (q.from() != null && q.to() != null) {
            if (q.from().isAfter(q.to())) {
                return Result.invalid("from", "Start date must be on or before end date.");
            }
            boolean unscoped = q.runId() == null && q.sourceId() == null;
            if (unscoped && Duration.between(q.from(), q.to()).compareTo(MAX_UNSCOPED_RANGE) > 0) {
                return Result.invalid("to", "Choose a date range of at most 366 days, or pick a source or run.");
            }
        }
        IngestionLogFilter filter = new IngestionLogFilter(q.runId(), q.sourceId(), q.outcomes(), q.trigger(),
                q.runScope(), q.from(), q.to());
        return Result.ok(log.search(filter, PageRequest.of(q.page(), q.pageSize())).map(IngestionLogEntryView::from));
    }
}
