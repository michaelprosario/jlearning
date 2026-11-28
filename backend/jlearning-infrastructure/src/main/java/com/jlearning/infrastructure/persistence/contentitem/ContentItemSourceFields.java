package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.infrastructure.persistence.contentsource.ContentSourceDocument;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Keeps the source fields copied onto {@code content_items} (DM-3) in step with
 * {@code content_sources}. Items get them when saved, and every source save pushes any change
 * (rename, deactivate, reactivate) to that source's items with one {@code updateMany}.
 */
@Component
public class ContentItemSourceFields {

    private final MongoTemplate mongo;

    public ContentItemSourceFields(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Fills the copied source fields on an item about to be saved. */
    void apply(ContentItemDocument item) {
        Query query = new Query(Criteria.where("_id").is(item.getSourceId()));
        query.fields().include("name", "type", "status");
        ContentSourceDocument source = mongo.findOne(query, ContentSourceDocument.class);
        if (source == null) {
            item.setSourceName(null);
            item.setSourceType(null);
            item.setSourceActive(false);
            return;
        }
        item.setSourceName(source.getName());
        item.setSourceType(source.getType());
        item.setSourceActive(source.getStatus() == SourceStatus.ACTIVE);
    }

    /**
     * Copies the source's current name, type and status to its items. Only items that differ are
     * written, so the usual case (nothing changed) is a cheap indexed no-op.
     *
     * @return the number of items changed
     */
    public long sync(UUID sourceId, String name, SourceType type, boolean active) {
        Query stale = new Query(Criteria.where("sourceId").is(sourceId).orOperator(
                Criteria.where("sourceName").ne(name),
                Criteria.where("sourceType").ne(type),
                Criteria.where("sourceActive").ne(active)));
        Update update = new Update().set("sourceName", name).set("sourceType", type).set("sourceActive", active);
        return mongo.updateMulti(stale, update, ContentItemDocument.class).getModifiedCount();
    }

    public long sync(ContentSourceDocument source) {
        return sync(source.getId(), source.getName(), source.getType(), source.getStatus() == SourceStatus.ACTIVE);
    }
}
