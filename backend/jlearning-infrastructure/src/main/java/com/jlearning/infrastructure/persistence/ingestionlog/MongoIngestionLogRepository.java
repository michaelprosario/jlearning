package com.jlearning.infrastructure.persistence.ingestionlog;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.port.IngestionLogFilter;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;
import java.util.UUID;

/**
 * ADM-05 ingestion log in MongoDB. Not a component on its own: {@code IngestionInfrastructureConfiguration}
 * exposes it, or a no-op when the log is turned off.
 */
public class MongoIngestionLogRepository implements IngestionLogRepository {

    public static final String RUN_INDEX = "ix_ingestion_log_run";
    public static final String SOURCE_INDEX = "ix_ingestion_log_source";
    public static final String OUTCOME_INDEX = "ix_ingestion_log_outcome";
    public static final String TTL_INDEX = "ttl_ingestion_log_occurred";

    private final MongoTemplate mongo;
    private final IngestionLogEntryDocumentMapper mapper;

    public MongoIngestionLogRepository(MongoTemplate mongo, IngestionLogEntryDocumentMapper mapper) {
        this.mongo = mongo;
        this.mapper = mapper;
    }

    @Override
    public void appendAll(List<IngestionLogEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        mongo.insert(entries.stream().map(mapper::toDocument).toList(), IngestionLogEntryDocument.class);
    }

    @Override
    public PageResult<IngestionLogEntry> search(IngestionLogFilter filter, PageRequest page) {
        Query query = new Query(criteria(filter));
        long total = mongo.count(query, IngestionLogEntryDocument.class);
        query.with(Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.asc("_id")))
                .skip((long) page.page() * page.pageSize())
                .limit(page.pageSize());
        List<IngestionLogEntry> items = mongo.find(query, IngestionLogEntryDocument.class).stream()
                .map(mapper::toDomain)
                .toList();
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    @Override
    public boolean existsForRun(UUID runId) {
        return mongo.exists(Query.query(Criteria.where("runId").is(runId)), IngestionLogEntryDocument.class);
    }

    static Criteria criteria(IngestionLogFilter f) {
        Criteria c = new Criteria();
        if (f.runId() != null) {
            c.and("runId").is(f.runId());
        }
        if (f.sourceId() != null) {
            c.and("sourceId").is(f.sourceId());
        }
        if (!f.outcomes().isEmpty()) {
            c.and("outcome").in(f.outcomes().stream().map(Enum::name).toList());
        }
        if (f.trigger() != null) {
            c.and("trigger").is(f.trigger().name());
        }
        if (f.runScope() != null) {
            c.and("runScope").is(f.runScope().name());
        }
        if (f.from() != null || f.to() != null) {
            Criteria at = c.and("occurredAt");
            if (f.from() != null) {
                at.gte(f.from());
            }
            if (f.to() != null) {
                at.lt(f.to());
            }
        }
        return c;
    }
}
