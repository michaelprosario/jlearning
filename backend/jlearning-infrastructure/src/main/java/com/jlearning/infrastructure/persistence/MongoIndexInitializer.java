package com.jlearning.infrastructure.persistence;

import com.jlearning.core.ingestion.domain.RunStatus;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import com.jlearning.infrastructure.persistence.embedding.ContentItemEmbeddingDocument;
import com.jlearning.infrastructure.persistence.embedding.MongoContentItemEmbeddingRepository;
import com.jlearning.infrastructure.persistence.ingestionlog.IngestionLogEntryDocument;
import com.jlearning.infrastructure.persistence.ingestionlog.MongoIngestionLogRepository;
import com.jlearning.infrastructure.persistence.bookmark.BookmarkDocument;
import com.jlearning.infrastructure.persistence.bookmark.MongoBookmarkRepository;
import com.jlearning.infrastructure.persistence.contentitem.ContentItemDocument;
import com.jlearning.infrastructure.persistence.contentitem.MongoContentItemRepository;
import com.jlearning.infrastructure.persistence.contentitem.MongoPodcastCatalog;
import com.jlearning.infrastructure.persistence.contentsource.ContentSourceDocument;
import com.jlearning.infrastructure.persistence.ingestionrun.IngestionRunDocument;
import com.jlearning.infrastructure.persistence.contentsource.MongoContentSourceRepository;
import com.jlearning.infrastructure.persistence.user.MongoUserRepository;
import com.jlearning.infrastructure.persistence.user.UserDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.TextIndexDefinition;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Creates the indexes listed in domainEntities.md at startup. Unique indexes have fixed names so
 * duplicate-key errors can be traced back to the field they protect.
 */
@Component
public class MongoIndexInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    private final MongoTemplate mongo;
    private final Duration logRetention;

    public MongoIndexInitializer(MongoTemplate mongo, IngestionProperties ingestion) {
        this.mongo = mongo;
        this.logRetention = ingestion.log().retention();
    }

    @Override
    public void afterPropertiesSet() {
        IndexOperations users = mongo.indexOps(UserDocument.class);
        users.ensureIndex(new Index("username", Sort.Direction.ASC).unique().named(MongoUserRepository.USERNAME_INDEX));
        users.ensureIndex(new Index("email", Sort.Direction.ASC).unique().named(MongoUserRepository.EMAIL_INDEX));
        users.ensureIndex(new Index("roles", Sort.Direction.ASC).named("ix_users_roles"));

        IndexOperations sources = mongo.indexOps(ContentSourceDocument.class);
        sources.ensureIndex(new Index("nameLower", Sort.Direction.ASC).unique()
                .named(MongoContentSourceRepository.NAME_INDEX));
        sources.ensureIndex(new Index("feedLocator", Sort.Direction.ASC).unique()
                .named(MongoContentSourceRepository.FEED_LOCATOR_INDEX));
        sources.ensureIndex(new Index("status", Sort.Direction.ASC).on("ingestionEnabled", Sort.Direction.ASC)
                .named("ix_content_sources_status_ingestion"));

        IndexOperations items = mongo.indexOps(ContentItemDocument.class);
        items.ensureIndex(new Index("sourceId", Sort.Direction.ASC).on("externalId", Sort.Direction.ASC).unique()
                .named(MongoContentItemRepository.SOURCE_EXTERNAL_ID_INDEX));
        items.ensureIndex(new Index("sourceId", Sort.Direction.ASC).on("contentDate", Sort.Direction.DESC)
                .named("ix_content_items_source_date"));
        items.ensureIndex(new Index("needsEmbedding", Sort.Direction.ASC)
                .partial(PartialIndexFilter.of(Criteria.where("needsEmbedding").is(true)))
                .named("ix_content_items_needs_embedding"));
        // LRN-04 recent list and every learner list: visible items of active sources, newest first.
        items.ensureIndex(new Index("sourceActive", Sort.Direction.ASC).on("visibility", Sort.Direction.ASC)
                .on("contentDate", Sort.Direction.DESC).named(MongoPodcastCatalog.LISTING_INDEX));
        // LRN-03 keyword search. A collection has at most one text index; weights rank title matches first.
        items.ensureIndex(TextIndexDefinition.builder()
                .named(MongoPodcastCatalog.TEXT_INDEX)
                .onField("title", 10F)
                .onField("tags", 5F)
                .onField("sourceName", 3F)
                .onField("descriptionText", 1F)
                .withDefaultLanguage("english")
                .build());

        // ING-05: one embedding per item per model; the Atlas vector index is created by VectorSearchIndexInitializer.
        mongo.indexOps(ContentItemEmbeddingDocument.class).ensureIndex(new Index("contentItemId", Sort.Direction.ASC)
                .on("model", Sort.Direction.ASC).unique().named(MongoContentItemEmbeddingRepository.ITEM_MODEL_INDEX));

        IndexOperations bookmarks = mongo.indexOps(BookmarkDocument.class);
        bookmarks.ensureIndex(new Index("userId", Sort.Direction.ASC).on("contentItemId", Sort.Direction.ASC)
                .unique().named(MongoBookmarkRepository.USER_ITEM_INDEX));
        bookmarks.ensureIndex(new Index("userId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC)
                .named(MongoBookmarkRepository.USER_CREATED_INDEX));

        IndexOperations runs = mongo.indexOps(IngestionRunDocument.class);
        runs.ensureIndex(new Index("startedAt", Sort.Direction.DESC).named("ix_ingestion_runs_started"));
        runs.ensureIndex(new Index("status", Sort.Direction.ASC)
                .partial(PartialIndexFilter.of(Criteria.where("status").is(RunStatus.RUNNING.name())))
                .named("ix_ingestion_runs_running"));

        IndexOperations ingestionLog = mongo.indexOps(IngestionLogEntryDocument.class);
        ingestionLog.ensureIndex(new Index("runId", Sort.Direction.ASC).on("occurredAt", Sort.Direction.DESC)
                .named(MongoIngestionLogRepository.RUN_INDEX));
        ingestionLog.ensureIndex(new Index("sourceId", Sort.Direction.ASC).on("occurredAt", Sort.Direction.DESC)
                .named(MongoIngestionLogRepository.SOURCE_INDEX));
        ingestionLog.ensureIndex(new Index("outcome", Sort.Direction.ASC).on("occurredAt", Sort.Direction.DESC)
                .named(MongoIngestionLogRepository.OUTCOME_INDEX));
        ensureLogTtlIndex(ingestionLog);
        log.info("MongoDB indexes verified");
    }

    /**
     * ADM-05 retention. Creating a TTL index again with a different expiry fails, so when the
     * configured retention has changed the existing index is updated with {@code collMod}.
     */
    private void ensureLogTtlIndex(IndexOperations ingestionLog) {
        Optional<IndexInfo> existing = ingestionLog.getIndexInfo().stream()
                .filter(i -> MongoIngestionLogRepository.TTL_INDEX.equals(i.getName()))
                .findFirst();
        if (existing.isEmpty()) {
            ingestionLog.ensureIndex(new Index("occurredAt", Sort.Direction.DESC).expire(logRetention)
                    .named(MongoIngestionLogRepository.TTL_INDEX));
            return;
        }
        if (!existing.get().getExpireAfter().map(logRetention::equals).orElse(false)) {
            mongo.getDb().runCommand(new org.bson.Document("collMod", IngestionLogEntryDocument.COLLECTION)
                    .append("index", new org.bson.Document("name", MongoIngestionLogRepository.TTL_INDEX)
                            .append("expireAfterSeconds", logRetention.toSeconds())));
            log.info("Ingestion log retention changed to {}", logRetention);
        }
    }
}
