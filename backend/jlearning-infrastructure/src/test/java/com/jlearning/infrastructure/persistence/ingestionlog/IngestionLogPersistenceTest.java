package com.jlearning.infrastructure.persistence.ingestionlog;

import com.jlearning.core.ingestion.domain.FailureStage;
import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import com.jlearning.core.ingestion.domain.IngestionLogOutcome;
import com.jlearning.core.ingestion.domain.IngestionTrigger;
import com.jlearning.core.ingestion.domain.RunScope;
import com.jlearning.core.ingestion.port.IngestionLogFilter;
import org.bson.Document;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionLogPersistenceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");

    private final IngestionLogEntryDocumentMapper mapper = new IngestionLogEntryDocumentMapperImpl();

    @Test
    void entriesRoundTripThroughTheDocument() {
        IngestionLogEntry entry = new IngestionLogEntry(UUID.randomUUID(), UUID.randomUUID(),
                IngestionTrigger.SOURCE_ADDED, RunScope.SINGLE_SOURCE, UUID.randomUUID(), "SE Radio",
                UUID.randomUUID(), "ep1", "Episode 1", IngestionLogOutcome.ITEM_FAILED, FailureStage.SAVE,
                "Could not be saved: disk full", NOW);

        IngestionLogEntryDocument document = mapper.toDocument(entry);

        assertThat(document.getOutcome()).isEqualTo(IngestionLogOutcome.ITEM_FAILED);
        assertThat(document.getRunScope()).isEqualTo(RunScope.SINGLE_SOURCE);
        assertThat(mapper.toDomain(document)).isEqualTo(entry);
    }

    @Test
    void anEmptyFilterMatchesEverything() {
        assertThat(MongoIngestionLogRepository.criteria(IngestionLogFilter.NONE).getCriteriaObject()).isEmpty();
    }

    @Test
    void everyFilterBecomesACondition() {
        UUID run = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        IngestionLogFilter filter = new IngestionLogFilter(run, source, Set.of(IngestionLogOutcome.SOURCE_FAILED),
                IngestionTrigger.SCHEDULED, RunScope.ALL_SOURCES, NOW.minusSeconds(60), NOW);

        Document query = MongoIngestionLogRepository.criteria(filter).getCriteriaObject();

        assertThat(query.get("runId")).isEqualTo(run);
        assertThat(query.get("sourceId")).isEqualTo(source);
        assertThat(query.get("outcome", Document.class).get("$in")).isEqualTo(List.of("SOURCE_FAILED"));
        assertThat(query.get("trigger")).isEqualTo("SCHEDULED");
        assertThat(query.get("runScope")).isEqualTo("ALL_SOURCES");
        Document at = query.get("occurredAt", Document.class);
        assertThat(at.get("$gte")).isEqualTo(NOW.minusSeconds(60));
        assertThat(at.get("$lt")).isEqualTo(NOW);
    }
}
