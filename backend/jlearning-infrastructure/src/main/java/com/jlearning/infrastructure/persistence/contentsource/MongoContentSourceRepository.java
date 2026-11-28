package com.jlearning.infrastructure.persistence.contentsource;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.infrastructure.persistence.MongoErrorTranslator;
import com.jlearning.infrastructure.persistence.contentitem.ContentItemSourceFields;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Repository
public class MongoContentSourceRepository implements ContentSourceRepository {

    public static final String NAME_INDEX = "ux_content_sources_name_lower";
    public static final String FEED_LOCATOR_INDEX = "ux_content_sources_feed_locator";
    private static final Map<String, String> UNIQUE_FIELDS =
            Map.of(NAME_INDEX, "name", FEED_LOCATOR_INDEX, "feedLocator");

    private final SpringDataContentSourceRepository repository;
    private final MongoTemplate mongo;
    private final ContentSourceDocumentMapper mapper;
    private final ContentItemSourceFields itemSourceFields;

    public MongoContentSourceRepository(SpringDataContentSourceRepository repository, MongoTemplate mongo,
                                        ContentSourceDocumentMapper mapper, ContentItemSourceFields itemSourceFields) {
        this.repository = repository;
        this.mongo = mongo;
        this.mapper = mapper;
        this.itemSourceFields = itemSourceFields;
    }

    @Override
    public Optional<ContentSource> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public boolean existsByNameKey(String nameKey, UUID excludeId) {
        return excludeId == null
                ? repository.existsByNameLower(nameKey)
                : repository.existsByNameLowerAndIdNot(nameKey, excludeId);
    }

    @Override
    public boolean existsByFeedLocator(String feedLocator, UUID excludeId) {
        return excludeId == null
                ? repository.existsByFeedLocator(feedLocator)
                : repository.existsByFeedLocatorAndIdNot(feedLocator, excludeId);
    }

    /**
     * Also copies the source's name, type and status onto its items (DM-3), so renaming or
     * deactivating a source takes effect in learner lists straight away.
     */
    @Override
    public ContentSource save(ContentSource source) {
        ContentSourceDocument saved = MongoErrorTranslator.translate(UNIQUE_FIELDS,
                () -> repository.save(mapper.toDocument(source)));
        itemSourceFields.sync(saved);
        return mapper.toDomain(saved);
    }

    @Override
    public List<ContentSource> findIngestible() {
        Query query = new Query(where("status").is(SourceStatus.ACTIVE).and("ingestionEnabled").is(true))
                .with(Sort.by("nameLower"));
        return mongo.find(query, ContentSourceDocument.class).stream().map(mapper::toDomain).toList();
    }

    @Override
    public PageResult<ContentSource> search(Criteria criteria, PageRequest page) {
        List<org.springframework.data.mongodb.core.query.Criteria> filters = new ArrayList<>();
        if (criteria.keyword() != null) {
            // Quoted so user input is matched literally, never as a regular expression.
            Pattern pattern = Pattern.compile(Pattern.quote(criteria.keyword()), Pattern.CASE_INSENSITIVE);
            filters.add(new org.springframework.data.mongodb.core.query.Criteria().orOperator(
                    where("name").regex(pattern), where("description").regex(pattern)));
        }
        if (criteria.type() != null) {
            filters.add(where("type").is(criteria.type()));
        }
        if (criteria.status() != null) {
            filters.add(where("status").is(criteria.status()));
        }
        Query query = filters.isEmpty()
                ? new Query()
                : new Query(new org.springframework.data.mongodb.core.query.Criteria().andOperator(filters));

        long total = mongo.count(query, ContentSourceDocument.class);
        query.with(Sort.by("nameLower")).skip((long) page.page() * page.pageSize()).limit(page.pageSize());
        List<ContentSource> items = mongo.find(query, ContentSourceDocument.class).stream()
                .map(mapper::toDomain)
                .toList();
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    private static org.springframework.data.mongodb.core.query.Criteria where(String field) {
        return org.springframework.data.mongodb.core.query.Criteria.where(field);
    }
}
