package com.jlearning.infrastructure.persistence.ingestionrun;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MongoIngestionRunRepository implements IngestionRunRepository {

    private final SpringDataIngestionRunRepository repository;
    private final MongoTemplate mongo;
    private final IngestionRunDocumentMapper mapper;

    public MongoIngestionRunRepository(SpringDataIngestionRunRepository repository, MongoTemplate mongo,
                                       IngestionRunDocumentMapper mapper) {
        this.repository = repository;
        this.mongo = mongo;
        this.mapper = mapper;
    }

    @Override
    public IngestionRun save(IngestionRun run) {
        repository.save(mapper.toDocument(run));
        return run;
    }

    @Override
    public Optional<IngestionRun> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<IngestionRun> findRunning() {
        return repository.findByStatus(RunStatus.RUNNING).stream().map(mapper::toDomain).toList();
    }

    @Override
    public PageResult<IngestionRunSummary> findSummaries(PageRequest page) {
        long total = mongo.count(new Query(), IngestionRunDocument.class);
        Query query = new Query()
                .with(Sort.by(Sort.Direction.DESC, "startedAt"))
                .skip((long) page.page() * page.pageSize())
                .limit(page.pageSize());
        query.fields().exclude("sourceResults");
        List<IngestionRunSummary> items = mongo.find(query, IngestionRunDocument.class).stream()
                .map(mapper::toSummary)
                .toList();
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }
}
