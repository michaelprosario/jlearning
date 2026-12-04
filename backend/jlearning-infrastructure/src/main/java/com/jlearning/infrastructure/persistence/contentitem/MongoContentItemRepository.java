package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.infrastructure.persistence.MongoErrorTranslator;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MongoContentItemRepository implements ContentItemRepository {

    public static final String SOURCE_EXTERNAL_ID_INDEX = "ux_content_items_source_external_id";
    private static final Map<String, String> UNIQUE_FIELDS = Map.of(SOURCE_EXTERNAL_ID_INDEX, "externalId");

    private final SpringDataContentItemRepository repository;
    private final ContentItemDocumentMapper mapper;
    private final ContentItemSourceFields sourceFields;
    private final MongoTemplate mongo;

    public MongoContentItemRepository(SpringDataContentItemRepository repository, ContentItemDocumentMapper mapper,
                                      ContentItemSourceFields sourceFields, MongoTemplate mongo) {
        this.repository = repository;
        this.mapper = mapper;
        this.sourceFields = sourceFields;
        this.mongo = mongo;
    }

    @Override
    public Optional<ContentItem> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Map<String, ContentItem> findBySourceIdAndExternalIds(UUID sourceId, Collection<String> externalIds) {
        Map<String, ContentItem> found = new LinkedHashMap<>();
        if (externalIds.isEmpty()) {
            return found;
        }
        repository.findBySourceIdAndExternalIdIn(sourceId, externalIds)
                .forEach(doc -> found.put(doc.getExternalId(), mapper.toDomain(doc)));
        return found;
    }

    @Override
    public long countBySourceId(UUID sourceId) {
        return repository.countBySourceId(sourceId);
    }

    @Override
    public List<ContentItem> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<ContentItem> found = new ArrayList<>();
        repository.findAllById(ids).forEach(doc -> found.add(mapper.toDomain(doc)));
        return found;
    }

    @Override
    public List<ContentItem> findNeedingEmbedding(UUID afterId, int limit) {
        return page(Criteria.where("needsEmbedding").is(true), afterId, limit);
    }

    @Override
    public List<ContentItem> findPage(UUID afterId, int limit) {
        return page(new Criteria(), afterId, limit);
    }

    private List<ContentItem> page(Criteria criteria, UUID afterId, int limit) {
        if (afterId != null) {
            criteria = criteria.and("_id").gt(afterId);
        }
        Query query = new Query(criteria).with(Sort.by(Sort.Direction.ASC, "_id")).limit(limit);
        return mongo.find(query, ContentItemDocument.class).stream().map(mapper::toDomain).toList();
    }

    /** A targeted update, not a save: it leaves {@code version} alone so it can't conflict with an edit. */
    @Override
    public void markEmbedded(UUID id, String contentHash) {
        mongo.updateFirst(new Query(Criteria.where("_id").is(id).and("contentHash").is(contentHash)),
                Update.update("needsEmbedding", false), ContentItemDocument.class);
    }

    @Override
    public long countNeedingEmbedding() {
        return mongo.count(new Query(Criteria.where("needsEmbedding").is(true)), ContentItemDocument.class);
    }

    @Override
    public long countAll() {
        return repository.count();
    }

    @Override
    public ContentItem save(ContentItem item) {
        ContentItemDocument document = mapper.toDocument(item);
        sourceFields.apply(document);
        return MongoErrorTranslator.translate(UNIQUE_FIELDS, () -> mapper.toDomain(repository.save(document)));
    }
}
