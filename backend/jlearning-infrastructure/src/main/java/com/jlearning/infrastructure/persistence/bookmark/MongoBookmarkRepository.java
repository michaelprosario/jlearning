package com.jlearning.infrastructure.persistence.bookmark;

import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.infrastructure.persistence.MongoErrorTranslator;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class MongoBookmarkRepository implements BookmarkRepository {

    public static final String USER_ITEM_INDEX = "ux_bookmarks_user_item";
    public static final String USER_CREATED_INDEX = "ix_bookmarks_user_created";
    private static final Map<String, String> UNIQUE_FIELDS = Map.of(USER_ITEM_INDEX, "contentItemId");

    private final MongoTemplate mongo;
    private final BookmarkDocumentMapper mapper;

    public MongoBookmarkRepository(MongoTemplate mongo, BookmarkDocumentMapper mapper) {
        this.mongo = mongo;
        this.mapper = mapper;
    }

    @Override
    public boolean exists(UUID userId, UUID contentItemId) {
        return mongo.exists(byUserAndItem(userId, contentItemId), BookmarkDocument.class);
    }

    @Override
    public Bookmark save(Bookmark bookmark) {
        return MongoErrorTranslator.translate(UNIQUE_FIELDS,
                () -> mapper.toDomain(mongo.insert(mapper.toDocument(bookmark))));
    }

    @Override
    public boolean delete(UUID userId, UUID contentItemId) {
        return mongo.remove(byUserAndItem(userId, contentItemId), BookmarkDocument.class).getDeletedCount() > 0;
    }

    @Override
    public Set<UUID> findBookmarkedItemIds(UUID userId, Collection<UUID> contentItemIds) {
        if (contentItemIds.isEmpty()) {
            return Set.of();
        }
        Query query = new Query(Criteria.where("userId").is(userId).and("contentItemId").in(contentItemIds));
        query.fields().include("contentItemId");
        return mongo.find(query, BookmarkDocument.class).stream()
                .map(BookmarkDocument::getContentItemId)
                .collect(Collectors.toSet());
    }

    @Override
    public List<UUID> findItemIdsNewestFirst(UUID userId) {
        Query query = new Query(Criteria.where("userId").is(userId))
                .with(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("_id")));
        query.fields().include("contentItemId");
        return mongo.find(query, BookmarkDocument.class).stream().map(BookmarkDocument::getContentItemId).toList();
    }

    private static Query byUserAndItem(UUID userId, UUID contentItemId) {
        return new Query(Criteria.where("userId").is(userId).and("contentItemId").is(contentItemId));
    }
}
