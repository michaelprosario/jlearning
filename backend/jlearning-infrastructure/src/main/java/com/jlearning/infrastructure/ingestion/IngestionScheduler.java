package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.ingestion.usecase.IngestContentSourcesCommand;
import com.jlearning.core.ingestion.usecase.IngestContentSourcesHandler;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import com.jlearning.core.shared.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * ING-01: the daily run, at {@code jlearning.ingestion.cron} (default 02:00 UTC). Every instance
 * fires; the ingestion lock lets only one of them run.
 */
@Component
public class IngestionScheduler {

    private static final Logger log = LoggerFactory.getLogger(IngestionScheduler.class);

    private final IngestContentSourcesHandler handler;

    public IngestionScheduler(IngestContentSourcesHandler handler) {
        this.handler = handler;
    }

    @Scheduled(cron = "${jlearning.ingestion.cron:" + IngestionProperties.DEFAULT_CRON + "}",
            zone = "${jlearning.ingestion.zone:UTC}")
    public void runDaily() {
        Result<IngestionRunView> result = handler.handle(IngestContentSourcesCommand.scheduled());
        if (result.isFailure()) {
            log.info("Scheduled ingestion skipped: {}", result.getMessages());
        }
    }
}
