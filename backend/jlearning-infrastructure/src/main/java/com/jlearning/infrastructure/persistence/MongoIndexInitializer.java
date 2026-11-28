package com.jlearning.infrastructure.persistence;

import com.jlearning.core.ingestion.domain.RunStatus;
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
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.TextIndexDefinition;
import org.springframework.stereotype.Component;

/**
 * Creates the indexes listed in domainEntities.md at startup. Unique indexes have fixed names so
 * duplicate-key errors can be traced back to the field they protect.
 */
@Component
public class MongoIndexInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    private final MongoTemplate mongo;

    public MongoIndexInitializer(MongoTemplate mongo) {
        this.mongo = mongo;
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
        log.info("MongoDB indexes verified");
    }
}
