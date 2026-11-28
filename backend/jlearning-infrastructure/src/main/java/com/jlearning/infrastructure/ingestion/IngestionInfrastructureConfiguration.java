package com.jlearning.infrastructure.ingestion;

import com.mongodb.client.MongoCollection;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.mongo.MongoLockProvider;
import org.bson.Document;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(IngestionProperties.class)
public class IngestionInfrastructureConfiguration {

    /** Collection for ShedLock's lock records (see domainEntities.md, {@code shedlock}). */
    public static final String LOCK_COLLECTION = "shedlock";

    @Bean
    LockProvider ingestionLockProvider(MongoTemplate mongo) {
        MongoCollection<Document> locks = mongo.getDb().getCollection(LOCK_COLLECTION);
        return new MongoLockProvider(locks);
    }
}
