package com.jlearning.core.support;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.port.IngestionLogFilter;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class InMemoryIngestionLogRepository implements IngestionLogRepository {

    public final List<IngestionLogEntry> entries = new ArrayList<>();
    /** Each call to appendAll, in order, to check batching. */
    public final List<List<IngestionLogEntry>> batches = new ArrayList<>();
    /** When set, appendAll throws it instead of storing. */
    public RuntimeException failWith;
    public IngestionLogFilter lastFilter;
    public PageRequest lastPage;

    @Override
    public void appendAll(List<IngestionLogEntry> batch) {
        if (failWith != null) {
            throw failWith;
        }
        batches.add(List.copyOf(batch));
        entries.addAll(batch);
    }

    @Override
    public PageResult<IngestionLogEntry> search(IngestionLogFilter f, PageRequest page) {
        lastFilter = f;
        lastPage = page;
        List<IngestionLogEntry> all = entries.stream()
                .filter(e -> f.runId() == null || f.runId().equals(e.runId()))
                .filter(e -> f.sourceId() == null || f.sourceId().equals(e.sourceId()))
                .filter(e -> f.outcomes().isEmpty() || f.outcomes().contains(e.outcome()))
                .filter(e -> f.trigger() == null || f.trigger() == e.trigger())
                .filter(e -> f.runScope() == null || f.runScope() == e.runScope())
                .filter(e -> f.from() == null || !e.occurredAt().isBefore(f.from()))
                .filter(e -> f.to() == null || e.occurredAt().isBefore(f.to()))
                .sorted(Comparator.comparing(IngestionLogEntry::occurredAt).reversed()
                        .thenComparing(IngestionLogEntry::id))
                .toList();
        List<IngestionLogEntry> slice = all.stream()
                .skip((long) page.page() * page.pageSize()).limit(page.pageSize()).toList();
        return new PageResult<>(slice, page.page(), page.pageSize(), all.size());
    }

    @Override
    public boolean existsForRun(UUID runId) {
        return entries.stream().anyMatch(e -> e.runId().equals(runId));
    }
}
