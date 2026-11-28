package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Learner reads over {@code content_items}. "Visible" is {@code sourceActive && visibility == VISIBLE},
 * using the copied source fields (DM-3). Keyword search uses the weighted text index
 * {@link #TEXT_INDEX}, which works on any MongoDB 7 server, Atlas or not.
 */
@Repository
public class MongoPodcastCatalog implements PodcastCatalog {

    public static final String TEXT_INDEX = "ix_content_items_text";
    public static final String LISTING_INDEX = "ix_content_items_listing";

    /** Long fields a list row never shows. */
    private static final String[] LIST_EXCLUDED_FIELDS = {"description", "descriptionText"};

    private final MongoTemplate mongo;
    private final ContentItemDocumentMapper mapper;

    public MongoPodcastCatalog(MongoTemplate mongo, ContentItemDocumentMapper mapper) {
        this.mongo = mongo;
        this.mapper = mapper;
    }

    @Override
    public PageResult<ListedPodcast> search(SearchCriteria criteria, PageRequest page) {
        Criteria filter = visible();
        if (criteria.sourceId() != null) {
            filter = filter.and("sourceId").is(criteria.sourceId());
        }
        if (criteria.mediaType() != null) {
            filter = filter.and("mediaType").is(criteria.mediaType());
        }
        if (criteria.keyword() == null) {
            return newestFirst(new Query(filter), page);
        }

        // MongoDB text search: words are stemmed and OR-ed, "quoted phrases" must all appear.
        TextCriteria text = TextCriteria.forDefaultLanguage().matching(criteria.keyword());
        long total = mongo.count(new Query(filter).addCriteria(text), ContentItemDocument.class);
        Query query = TextQuery.queryText(text).sortByScore().addCriteria(filter)
                .with(Sort.by(Sort.Order.desc("contentDate"), Sort.Order.desc("_id")));
        return page(query, page, total);
    }

    @Override
    public PageResult<ListedPodcast> recent(PageRequest page) {
        return newestFirst(new Query(visible()), page);
    }

    @Override
    public Optional<ListedPodcast> findVisible(UUID contentItemId) {
        ContentItemDocument doc = mongo.findOne(new Query(visible().and("_id").is(contentItemId)),
                ContentItemDocument.class);
        return Optional.ofNullable(doc).map(this::listed);
    }

    @Override
    public List<ListedPodcast> findVisibleByIds(Collection<UUID> contentItemIds) {
        if (contentItemIds.isEmpty()) {
            return List.of();
        }
        Query query = new Query(visible().and("_id").in(contentItemIds));
        query.fields().exclude(LIST_EXCLUDED_FIELDS);
        return mongo.find(query, ContentItemDocument.class).stream().map(this::listed).toList();
    }

    @Override
    public Set<UUID> filterVisible(Collection<UUID> contentItemIds) {
        if (contentItemIds.isEmpty()) {
            return Set.of();
        }
        Query query = new Query(visible().and("_id").in(contentItemIds));
        query.fields().include("_id");
        return mongo.find(query, IdOnly.class, ContentItemDocument.COLLECTION).stream()
                .map(IdOnly::id)
                .collect(Collectors.toSet());
    }

    private PageResult<ListedPodcast> newestFirst(Query query, PageRequest page) {
        long total = mongo.count(query, ContentItemDocument.class);
        query.with(Sort.by(Sort.Order.desc("contentDate"), Sort.Order.desc("_id")));
        return page(query, page, total);
    }

    private PageResult<ListedPodcast> page(Query query, PageRequest page, long total) {
        query.skip((long) page.page() * page.pageSize()).limit(page.pageSize());
        query.fields().exclude(LIST_EXCLUDED_FIELDS);
        List<ListedPodcast> items = mongo.find(query, ContentItemDocument.class).stream().map(this::listed).toList();
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    private ListedPodcast listed(ContentItemDocument doc) {
        return new ListedPodcast(mapper.toDomain(doc), doc.getSourceName());
    }

    private static Criteria visible() {
        return Criteria.where("sourceActive").is(true).and("visibility").is(ItemVisibility.VISIBLE);
    }

    record IdOnly(@org.springframework.data.annotation.Id UUID id) {
    }
}
