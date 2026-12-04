package com.jlearning.infrastructure.embedding;

import com.jlearning.core.embedding.port.EmbeddingLock;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.shared.port.Clock;
import net.javacrumbs.shedlock.core.LockProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Embedding adapters (ING-05, ADM-06), chosen by {@code jlearning.embedding.*} (docs/semanticSearch.md §8.4). */
@Configuration
@EnableConfigurationProperties(EmbeddingProperties.class)
public class EmbeddingInfrastructureConfiguration {

    /**
     * The in-process bge model, or {@link EmbeddingProvider#DISABLED}. When enabled, startup fails if
     * the model files are missing, so a deployment can't silently run without embeddings.
     */
    @Bean
    EmbeddingProvider embeddingProvider(EmbeddingProperties properties) {
        if (!properties.enabled()) {
            return EmbeddingProvider.DISABLED;
        }
        return new OnnxBgeEmbeddingProvider(properties.modelDir(), properties.modelName(), properties.threads());
    }

    @Bean
    VectorSearch vectorSearch(EmbeddingProperties properties, MongoTemplate mongo) {
        return properties.search().mode() == EmbeddingProperties.SearchMode.EXACT
                ? new ExactVectorSearch(mongo)
                : new AtlasVectorSearch(mongo, properties.search().indexName());
    }

    /** Creates the Atlas vector index; does nothing unless embeddings are on and Atlas search is used. */
    @Bean
    VectorSearchIndexInitializer vectorSearchIndexInitializer(EmbeddingProperties properties,
                                                              EmbeddingProvider provider, MongoTemplate mongo) {
        boolean active = provider.isEnabled() && properties.search().mode() == EmbeddingProperties.SearchMode.ATLAS;
        return new VectorSearchIndexInitializer(mongo, properties.search().indexName(), provider.dimensions(), active);
    }

    @Bean
    EmbeddingLock embeddingLock(LockProvider lockProvider, EmbeddingProperties properties, Clock clock) {
        return new ShedLockEmbeddingLock(lockProvider, properties.lockAtMostFor(), clock);
    }

    @Bean
    ContentEmbedder.Settings contentEmbedderSettings(EmbeddingProperties properties) {
        return new ContentEmbedder.Settings(properties.batchSize(), properties.maxItemsPerRun());
    }
}
