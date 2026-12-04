package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.embedding.domain.EmbeddingRunResult;
import com.jlearning.core.embedding.domain.EmbeddingSkipReason;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.port.IngestionObserver;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * ING-01: logs a summary of each run and records Micrometer metrics, which the web module exports
 * over OTLP (OpenTelemetry) when configured:
 * <ul>
 *   <li>{@code jlearning.ingestion.run.duration} (timer; tags trigger, status)</li>
 *   <li>{@code jlearning.ingestion.items} (counter; tag outcome = added, updated, skipped, failed)</li>
 *   <li>{@code jlearning.ingestion.source.failures} (counter; tag source)</li>
 *   <li>{@code jlearning.ingestion.log.write.failures} (counter)</li>
 *   <li>{@code jlearning.embedding.items} (counter; tag outcome = embedded, already_embedded, failed)</li>
 *   <li>{@code jlearning.embedding.duration} (timer)</li>
 * </ul>
 * It also writes each ingestion log entry (ADM-05) to the application log: failures at WARN, so they
 * reach the log pipeline even if storing them fails, and successes at DEBUG. The entry's run, source
 * and external ID are added to the MDC.
 */
@Component
public class MetricsIngestionObserver implements IngestionObserver {

    private static final Logger log = LoggerFactory.getLogger(MetricsIngestionObserver.class);

    private final MeterRegistry registry;

    public MetricsIngestionObserver(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void runFinished(IngestionRun run) {
        RunTotals totals = run.getTotals();
        Duration duration = run.getFinishedAt() == null
                ? Duration.ZERO
                : Duration.between(run.getStartedAt(), run.getFinishedAt());

        log.info("Ingestion run {} ({}) finished {} in {} s: {} sources ({} failed), {} added, {} updated, "
                        + "{} skipped, {} items failed{}",
                run.getId(), run.getTrigger(), run.getStatus(), duration.toSeconds(), totals.sourcesProcessed(),
                totals.sourcesFailed(), totals.added(), totals.updated(), totals.skipped(), totals.failed(),
                run.getFailureReason() == null ? "" : ". " + run.getFailureReason());

        Timer.builder("jlearning.ingestion.run.duration")
                .description("Duration of an ingestion run")
                .tag("trigger", run.getTrigger().name())
                .tag("status", run.getStatus().name())
                .register(registry)
                .record(duration);
        count("added", totals.added());
        count("updated", totals.updated());
        count("skipped", totals.skipped());
        count("failed", totals.failed());
        for (SourceRunResult result : run.getSourceResults()) {
            if (result.status() == SourceRunStatus.FAILED) {
                log.warn("Source '{}' failed: {}", result.sourceName(), String.join("; ", result.errors()));
                registry.counter("jlearning.ingestion.source.failures", "source", String.valueOf(result.sourceName()))
                        .increment();
            }
        }
    }

    @Override
    public void entriesProduced(List<IngestionLogEntry> entries) {
        for (IngestionLogEntry e : entries) {
            if (!e.isFailure() && !log.isDebugEnabled()) {
                continue;
            }
            try (MDC.MDCCloseable run = MDC.putCloseable("runId", String.valueOf(e.runId()));
                 MDC.MDCCloseable source = MDC.putCloseable("sourceId", String.valueOf(e.sourceId()));
                 MDC.MDCCloseable item = MDC.putCloseable("externalId", String.valueOf(e.externalId()))) {
                if (e.isFailure()) {
                    log.warn("Ingestion {} ({}) for '{}'{}: {}", e.outcome(), e.failureStage(), e.sourceName(),
                            e.itemTitle() == null ? "" : ", item \"" + e.itemTitle() + "\"", e.reason());
                } else {
                    log.debug("Ingestion {} item \"{}\" ({}) for '{}'", e.outcome(), e.itemTitle(), e.externalId(),
                            e.sourceName());
                }
            }
        }
    }

    @Override
    public void embeddingFinished(IngestionRun run, EmbeddingRunResult result) {
        if (result.skippedReason() == EmbeddingSkipReason.DISABLED) {
            log.info("Ingestion run {}: embeddings are turned off", run.getId());
            return;
        }
        log.info("Ingestion run {} embeddings ({}): {} checked, {} embedded, {} already current, {} failed in {} ms{}",
                run.getId(), result.model(), result.checked(), result.embedded(), result.alreadyEmbedded(),
                result.failed(), result.durationMs(),
                result.skippedReason() == null ? "" : " (" + result.skippedReason() + ")");
        registry.counter("jlearning.embedding.items", "outcome", "embedded").increment(result.embedded());
        registry.counter("jlearning.embedding.items", "outcome", "already_embedded").increment(result.alreadyEmbedded());
        registry.counter("jlearning.embedding.items", "outcome", "failed").increment(result.failed());
        Timer.builder("jlearning.embedding.duration")
                .description("Duration of an ingestion run's embedding phase")
                .register(registry)
                .record(Duration.ofMillis(result.durationMs()));
    }

    @Override
    public void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) {
        log.warn("Could not write {} ingestion log entries for run {}, source {}: {}", entryCount, run.getId(),
                sourceId, error.getMessage());
        registry.counter("jlearning.ingestion.log.write.failures").increment();
    }

    private void count(String outcome, int amount) {
        registry.counter("jlearning.ingestion.items", "outcome", outcome).increment(amount);
    }
}
