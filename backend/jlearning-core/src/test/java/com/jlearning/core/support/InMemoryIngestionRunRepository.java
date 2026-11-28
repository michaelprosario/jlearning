package com.jlearning.core.support;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryIngestionRunRepository implements IngestionRunRepository {

    public final Map<UUID, IngestionRun> runs = new LinkedHashMap<>();
    public int saveCount;

    @Override
    public IngestionRun save(IngestionRun run) {
        saveCount++;
        runs.put(run.getId(), run);
        return run;
    }

    @Override
    public Optional<IngestionRun> findById(UUID id) {
        return Optional.ofNullable(runs.get(id));
    }

    @Override
    public List<IngestionRun> findRunning() {
        return runs.values().stream().filter(IngestionRun::isRunning).toList();
    }

    @Override
    public PageResult<IngestionRunSummary> findSummaries(PageRequest page) {
        List<IngestionRunSummary> all = runs.values().stream()
                .sorted(Comparator.comparing(IngestionRun::getStartedAt).reversed())
                .map(IngestionRun::summary)
                .toList();
        List<IngestionRunSummary> slice = all.stream()
                .skip((long) page.page() * page.pageSize()).limit(page.pageSize()).toList();
        return new PageResult<>(slice, page.page(), page.pageSize(), all.size());
    }
}
