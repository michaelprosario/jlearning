package com.jlearning.web.config;

import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.catalog.port.FeedInspector;
import com.jlearning.core.catalog.port.OpmlParser;
import com.jlearning.core.catalog.port.YouTubeChannelResolver;
import com.jlearning.core.catalog.usecase.AddContentSourceHandler;
import com.jlearning.core.catalog.usecase.DeactivateContentSourceHandler;
import com.jlearning.core.catalog.usecase.FeedValidator;
import com.jlearning.core.catalog.usecase.GetContentSourceAdminHandler;
import com.jlearning.core.catalog.usecase.PreviewOpmlImportHandler;
import com.jlearning.core.catalog.usecase.ReactivateContentSourceHandler;
import com.jlearning.core.catalog.usecase.SearchContentSourcesAdminHandler;
import com.jlearning.core.catalog.usecase.SetSourceIngestionEnabledHandler;
import com.jlearning.core.catalog.usecase.UpdateContentSourceHandler;
import com.jlearning.core.catalog.usecase.ValidateContentSourceFeedHandler;
import com.jlearning.core.ingestion.port.ContentFeedProvider;
import com.jlearning.core.ingestion.port.IngestionLock;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.ingestion.usecase.BackgroundIngestion;
import com.jlearning.core.ingestion.usecase.GetIngestionRunDetailsHandler;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsHandler;
import com.jlearning.core.ingestion.usecase.IngestContentSourcesHandler;
import com.jlearning.core.ingestion.usecase.IngestionRunner;
import com.jlearning.core.ingestion.usecase.SearchIngestionLogHandler;
import com.jlearning.core.ingestion.usecase.SourceIngester;
import com.jlearning.core.ingestion.usecase.TriggerIngestionHandler;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;
import com.jlearning.core.embedding.port.EmbeddingLock;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.embedding.usecase.GetEmbeddingStatusHandler;
import com.jlearning.core.embedding.usecase.PopulateEmbeddingsHandler;
import com.jlearning.core.embedding.usecase.SemanticSearchHandler;
import com.jlearning.core.identity.port.PasswordHasher;
import com.jlearning.core.identity.port.TokenIssuer;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.identity.usecase.LoginHandler;
import com.jlearning.core.identity.usecase.LogoutHandler;
import com.jlearning.core.identity.usecase.RegisterLearnerHandler;
import com.jlearning.core.identity.usecase.SeedAdminHandler;
import com.jlearning.core.learning.port.BookmarkRepository;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.learning.usecase.AddBookmarkHandler;
import com.jlearning.core.learning.usecase.GetContentSourceHandler;
import com.jlearning.core.learning.usecase.GetMyBookmarksHandler;
import com.jlearning.core.learning.usecase.GetPodcastDetailsHandler;
import com.jlearning.core.learning.usecase.GetRecentPodcastsHandler;
import com.jlearning.core.learning.usecase.RemoveBookmarkHandler;
import com.jlearning.core.learning.usecase.SearchContentSourcesHandler;
import com.jlearning.core.learning.usecase.SearchPodcastsHandler;
import com.jlearning.core.shared.port.BackgroundTasks;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/** Wires the framework-free Core use cases to their Infrastructure adapters. */
@Configuration
public class UseCaseConfiguration {

    // Identity

    @Bean
    RegisterLearnerHandler registerLearnerHandler(UserRepository users, PasswordHasher hasher, IdGenerator ids, Clock clock) {
        return new RegisterLearnerHandler(users, hasher, ids, clock);
    }

    @Bean
    LoginHandler loginHandler(UserRepository users, PasswordHasher hasher, TokenIssuer tokens, Clock clock) {
        return new LoginHandler(users, hasher, tokens, clock);
    }

    @Bean
    LogoutHandler logoutHandler() {
        return new LogoutHandler();
    }

    @Bean
    SeedAdminHandler seedAdminHandler(UserRepository users, PasswordHasher hasher, IdGenerator ids, Clock clock) {
        return new SeedAdminHandler(users, hasher, ids, clock);
    }

    // Catalog administration

    @Bean
    FeedValidator feedValidator(FeedInspector inspector, YouTubeChannelResolver resolver) {
        return new FeedValidator(inspector, resolver);
    }

    @Bean
    ValidateContentSourceFeedHandler validateContentSourceFeedHandler(FeedValidator validator) {
        return new ValidateContentSourceFeedHandler(validator);
    }

    @Bean
    AddContentSourceHandler addContentSourceHandler(ContentSourceRepository sources, FeedValidator validator,
                                                    IdGenerator ids, Clock clock, BackgroundIngestion ingestion) {
        return new AddContentSourceHandler(sources, validator, ids, clock, ingestion);
    }

    @Bean
    PreviewOpmlImportHandler previewOpmlImportHandler(OpmlParser parser, ContentSourceRepository sources) {
        return new PreviewOpmlImportHandler(parser, sources);
    }

    @Bean
    UpdateContentSourceHandler updateContentSourceHandler(ContentSourceRepository sources, FeedValidator validator,
                                                          Clock clock) {
        return new UpdateContentSourceHandler(sources, validator, clock);
    }

    @Bean
    DeactivateContentSourceHandler deactivateContentSourceHandler(ContentSourceRepository sources, Clock clock) {
        return new DeactivateContentSourceHandler(sources, clock);
    }

    @Bean
    ReactivateContentSourceHandler reactivateContentSourceHandler(ContentSourceRepository sources, Clock clock) {
        return new ReactivateContentSourceHandler(sources, clock);
    }

    @Bean
    SetSourceIngestionEnabledHandler setSourceIngestionEnabledHandler(ContentSourceRepository sources, Clock clock) {
        return new SetSourceIngestionEnabledHandler(sources, clock);
    }

    @Bean
    GetContentSourceAdminHandler getContentSourceAdminHandler(ContentSourceRepository sources) {
        return new GetContentSourceAdminHandler(sources);
    }

    @Bean
    SearchContentSourcesAdminHandler searchContentSourcesAdminHandler(ContentSourceRepository sources) {
        return new SearchContentSourcesAdminHandler(sources);
    }

    // Ingestion

    @Bean
    SourceIngester sourceIngester(List<ContentFeedProvider> providers, ContentSourceRepository sources,
                                  ContentItemRepository items, IdGenerator ids, Clock clock) {
        return new SourceIngester(providers, sources, items, ids, clock);
    }

    @Bean
    IngestionRunner ingestionRunner(ContentSourceRepository sources, IngestionRunRepository runs, IngestionLock lock,
                                    SourceIngester ingester, IngestionObserver observer,
                                    IngestionLogRepository ingestionLog, ContentEmbedder embedder, IdGenerator ids,
                                    Clock clock) {
        return new IngestionRunner(sources, runs, lock, ingester, observer, ingestionLog, embedder, ids, clock);
    }

    @Bean
    BackgroundIngestion backgroundIngestion(IngestionRunner runner, BackgroundTasks tasks) {
        return new BackgroundIngestion(runner, tasks);
    }

    @Bean
    IngestContentSourcesHandler ingestContentSourcesHandler(IngestionRunner runner) {
        return new IngestContentSourcesHandler(runner);
    }

    @Bean
    TriggerIngestionHandler triggerIngestionHandler(BackgroundIngestion ingestion) {
        return new TriggerIngestionHandler(ingestion);
    }

    @Bean
    GetIngestionRunsHandler getIngestionRunsHandler(IngestionRunRepository runs) {
        return new GetIngestionRunsHandler(runs);
    }

    @Bean
    GetIngestionRunDetailsHandler getIngestionRunDetailsHandler(IngestionRunRepository runs,
                                                                IngestionLogRepository ingestionLog) {
        return new GetIngestionRunDetailsHandler(runs, ingestionLog);
    }

    @Bean
    SearchIngestionLogHandler searchIngestionLogHandler(IngestionLogRepository ingestionLog) {
        return new SearchIngestionLogHandler(ingestionLog);
    }

    // Embeddings and semantic search (ING-05, ADM-06)

    @Bean
    ContentEmbedder contentEmbedder(ContentItemRepository items, ContentItemEmbeddingRepository embeddings,
                                    EmbeddingProvider provider, EmbeddingLock lock, IdGenerator ids, Clock clock,
                                    ContentEmbedder.Settings settings) {
        return new ContentEmbedder(items, embeddings, provider, lock, ids, clock, settings);
    }

    @Bean
    PopulateEmbeddingsHandler populateEmbeddingsHandler(ContentEmbedder embedder, BackgroundTasks tasks) {
        return new PopulateEmbeddingsHandler(embedder, tasks);
    }

    @Bean
    GetEmbeddingStatusHandler getEmbeddingStatusHandler(ContentEmbedder embedder, ContentItemRepository items,
                                                        ContentItemEmbeddingRepository embeddings, VectorSearch search) {
        return new GetEmbeddingStatusHandler(embedder, items, embeddings, search);
    }

    @Bean
    SemanticSearchHandler semanticSearchHandler(EmbeddingProvider provider, VectorSearch search,
                                                ContentItemRepository items, ContentSourceRepository sources) {
        return new SemanticSearchHandler(provider, search, items, sources);
    }

    // Learning (LRN-03, LRN-04, LRN-06, LRN-07, LRN-08)

    @Bean
    SearchPodcastsHandler searchPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks,
                                                EmbeddingProvider provider, VectorSearch vectorSearch,
                                                SearchProperties search) {
        return new SearchPodcastsHandler(catalog, bookmarks, provider, vectorSearch, search.semanticEnabled());
    }

    @Bean
    GetRecentPodcastsHandler getRecentPodcastsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        return new GetRecentPodcastsHandler(catalog, bookmarks);
    }

    @Bean
    GetPodcastDetailsHandler getPodcastDetailsHandler(PodcastCatalog catalog, BookmarkRepository bookmarks) {
        return new GetPodcastDetailsHandler(catalog, bookmarks);
    }

    @Bean
    AddBookmarkHandler addBookmarkHandler(PodcastCatalog catalog, BookmarkRepository bookmarks, IdGenerator ids,
                                          Clock clock) {
        return new AddBookmarkHandler(catalog, bookmarks, ids, clock);
    }

    @Bean
    RemoveBookmarkHandler removeBookmarkHandler(BookmarkRepository bookmarks) {
        return new RemoveBookmarkHandler(bookmarks);
    }

    @Bean
    GetMyBookmarksHandler getMyBookmarksHandler(BookmarkRepository bookmarks, PodcastCatalog catalog) {
        return new GetMyBookmarksHandler(bookmarks, catalog);
    }

    @Bean
    SearchContentSourcesHandler searchContentSourcesHandler(ContentSourceRepository sources) {
        return new SearchContentSourcesHandler(sources);
    }

    @Bean
    GetContentSourceHandler getContentSourceHandler(ContentSourceRepository sources) {
        return new GetContentSourceHandler(sources);
    }
}
