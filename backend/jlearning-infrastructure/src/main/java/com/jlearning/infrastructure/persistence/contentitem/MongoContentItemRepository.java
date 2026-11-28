package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.infrastructure.persistence.MongoErrorTranslator;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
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

    public MongoContentItemRepository(SpringDataContentItemRepository repository, ContentItemDocumentMapper mapper,
                                      ContentItemSourceFields sourceFields) {
        this.repository = repository;
        this.mapper = mapper;
        this.sourceFields = sourceFields;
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
    public ContentItem save(ContentItem item) {
        ContentItemDocument document = mapper.toDocument(item);
        sourceFields.apply(document);
        return MongoErrorTranslator.translate(UNIQUE_FIELDS, () -> mapper.toDomain(repository.save(document)));
    }
}
