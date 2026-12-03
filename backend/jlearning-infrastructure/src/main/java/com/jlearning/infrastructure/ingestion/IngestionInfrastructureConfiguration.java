package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.infrastructure.persistence.ingestionlog.IngestionLogEntryDocumentMapper;
import com.jlearning.infrastructure.persistence.ingestionlog.MongoIngestionLogRepository;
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

    /** ADM-05: the MongoDB ingestion log, or a no-op when {@code jlearning.ingestion.log.enabled} is false. */
    @Bean
    IngestionLogRepository ingestionLogRepository(IngestionProperties properties, MongoTemplate mongo,
                                                  IngestionLogEntryDocumentMapper mapper) {
        return properties.log().enabled() ? new MongoIngestionLogRepository(mongo, mapper) : IngestionLogRepository.NONE;
    }
}
