package com.jlearning.core.ingestion.domain;

import java.util.List;

/** Sums over a run's source results, shown in the run history (ADM-03). */
public record RunTotals(int sourcesProcessed, int sourcesFailed, int added, int updated, int skipped, int failed) {

    public static final RunTotals ZERO = new RunTotals(0, 0, 0, 0, 0, 0);

    public static RunTotals of(List<SourceRunResult> results) {
        int sourcesFailed = 0;
        int added = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;
        for (SourceRunResult r : results) {
            if (r.status() == SourceRunStatus.FAILED) {
                sourcesFailed++;
            }
            added += r.added();
            updated += r.updated();
            skipped += r.skipped();
            failed += r.failed();
        }
        return new RunTotals(results.size(), sourcesFailed, added, updated, skipped, failed);
    }
}
