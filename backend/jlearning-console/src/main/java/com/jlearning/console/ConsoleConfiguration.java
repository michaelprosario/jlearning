package com.jlearning.console;

import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.embedding.port.ContentItemEmbeddingRepository;
import com.jlearning.core.embedding.port.EmbeddingLock;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import com.jlearning.core.embedding.usecase.ContentEmbedder;
import com.jlearning.core.ingestion.port.ContentFeedProvider;
import com.jlearning.core.ingestion.port.IngestionLock;
import com.jlearning.core.ingestion.port.IngestionLogRepository;
import com.jlearning.core.ingestion.port.IngestionObserver;
import com.jlearning.core.ingestion.port.IngestionRunRepository;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsHandler;
import com.jlearning.core.ingestion.usecase.IngestContentSourcesHandler;
import com.jlearning.core.ingestion.usecase.IngestionRunner;
import com.jlearning.core.ingestion.usecase.SourceIngester;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import com.jlearning.infrastructure.ingestion.MetricsIngestionObserver;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Duration;
import java.util.List;

/**
 * The console's composition root: the same Core ingestion use cases the web app wires in its
 * {@code UseCaseConfiguration}, plus console output (docs/ingestionConsoleApp.md §4.3).
 */
@Configuration
public class ConsoleConfiguration {

    public static final String DEFAULT_LOG_FILE = "logs/ingestion-console.log";

    /** Metrics from a short-lived process are kept in memory and dropped; the log file has the summary. */
    @Bean
    MeterRegistry meterRegistry() {
        return new SimpleMeterRegistry();
    }

    @Bean
    ConsolePrinter consolePrinter(Clock clock) {
        return new ConsolePrinter(System.out, System.err, clock, ConsolePrinter.isInteractiveTerminal());
    }

    @Bean(destroyMethod = "close")
    ConsoleProgressObserver consoleProgressObserver(ConsolePrinter printer,
                                                    @Value("${jlearning.console.heartbeat:30s}") Duration heartbeat) {
        return new ConsoleProgressObserver(printer, heartbeat);
    }

    @Bean
    @Primary
    IngestionObserver ingestionObserver(MetricsIngestionObserver metrics, ConsoleProgressObserver progress) {
        return IngestionObserver.composite(metrics, progress);
    }

    /** Waits for the current source (its time budget) plus a margin for saving, then gives up. */
    @Bean
    GracefulShutdown gracefulShutdown(ConsolePrinter printer, IngestionProperties properties,
                                      ConfigurableApplicationContext context) {
        GracefulShutdown shutdown = new GracefulShutdown(printer, properties.sourceTimeout().plusSeconds(30));
        shutdown.install(context);
        return shutdown;
    }

    // Core use cases, as in jlearning-web's UseCaseConfiguration.

    @Bean
    SourceIngester sourceIngester(List<ContentFeedProvider> providers, ContentSourceRepository sources,
                                  ContentItemRepository items, IdGenerator ids, Clock clock) {
        return new SourceIngester(providers, sources, items, ids, clock);
    }

    @Bean
    ContentEmbedder contentEmbedder(ContentItemRepository items, ContentItemEmbeddingRepository embeddings,
                                    EmbeddingProvider provider, EmbeddingLock lock, IdGenerator ids, Clock clock,
                                    ContentEmbedder.Settings settings) {
        return new ContentEmbedder(items, embeddings, provider, lock, ids, clock, settings);
    }

    @Bean
    IngestionRunner ingestionRunner(ContentSourceRepository sources, IngestionRunRepository runs, IngestionLock lock,
                                    SourceIngester ingester, IngestionObserver observer,
                                    IngestionLogRepository ingestionLog, ContentEmbedder embedder, IdGenerator ids,
                                    Clock clock) {
        return new IngestionRunner(sources, runs, lock, ingester, observer, ingestionLog, embedder, ids, clock);
    }

    @Bean
    IngestContentSourcesHandler ingestContentSourcesHandler(IngestionRunner runner) {
        return new IngestContentSourcesHandler(runner);
    }

    @Bean
    GetIngestionRunsHandler getIngestionRunsHandler(IngestionRunRepository runs) {
        return new GetIngestionRunsHandler(runs);
    }

    // Commands

    @Bean
    IngestCommand ingestCommand(IngestContentSourcesHandler handler, GetIngestionRunsHandler runs,
                                ConsoleProgressObserver progress, GracefulShutdown shutdown, ConsolePrinter printer,
                                @Value("${spring.data.mongodb.uri:}") String mongoUri,
                                @Value("${logging.file.name:" + DEFAULT_LOG_FILE + "}") String logFile) {
        return new IngestCommand(handler, runs, progress, shutdown, printer,
                new IngestCommand.ConsoleSettings(mongoUri, logFile));
    }

    @Bean
    StatusCommand statusCommand(GetIngestionRunsHandler runs, ConsolePrinter printer) {
        return new StatusCommand(runs, printer);
    }

    @Bean
    EmbedCommand embedCommand(ContentEmbedder embedder, GracefulShutdown shutdown, ConsolePrinter printer) {
        return new EmbedCommand(embedder, shutdown, printer);
    }

    @Bean
    ConsoleRunner consoleRunner(IngestCommand ingest, StatusCommand status, EmbedCommand embed, ConsolePrinter printer,
                                @Value("${logging.file.name:" + DEFAULT_LOG_FILE + "}") String logFile) {
        return new ConsoleRunner(ingest, status, embed, printer, logFile);
    }
}
