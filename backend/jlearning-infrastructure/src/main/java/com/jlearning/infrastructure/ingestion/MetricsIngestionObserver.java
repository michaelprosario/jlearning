package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.RunTotals;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.port.IngestionObserver;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * ING-01: logs a summary of each run and records Micrometer metrics, which the web module exports
 * over OTLP (OpenTelemetry) when configured:
 * <ul>
 *   <li>{@code jlearning.ingestion.run.duration} (timer; tags trigger, status)</li>
 *   <li>{@code jlearning.ingestion.items} (counter; tag outcome = added, updated, skipped, failed)</li>
 *   <li>{@code jlearning.ingestion.source.failures} (counter; tag source)</li>
 * </ul>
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

    private void count(String outcome, int amount) {
        registry.counter("jlearning.ingestion.items", "outcome", outcome).increment(amount);
    }
}
