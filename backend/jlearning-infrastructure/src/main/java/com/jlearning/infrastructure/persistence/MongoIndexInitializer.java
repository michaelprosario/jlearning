package com.jlearning.infrastructure.persistence;

import com.jlearning.infrastructure.persistence.contentsource.ContentSourceDocument;
import com.jlearning.infrastructure.persistence.contentsource.MongoContentSourceRepository;
import com.jlearning.infrastructure.persistence.user.MongoUserRepository;
import com.jlearning.infrastructure.persistence.user.UserDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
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
        log.info("MongoDB indexes verified");
    }
}
