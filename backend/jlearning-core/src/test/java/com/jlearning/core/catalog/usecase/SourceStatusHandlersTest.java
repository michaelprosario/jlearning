package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SourceStatusHandlersTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private InMemoryContentSourceRepository sources;
    private FixedClock clock;
    private ContentSource source;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        clock = new FixedClock(NOW);
        source = sources.save(ContentSource.create(UUID.randomUUID(), "SE Radio", null, SourceType.RSS,
                new FeedLocator("https://example.com/rss", "https://example.com/rss"), true, NOW));
    }

    @Test
    void deactivateAndReactivateAreIdempotent() {
        DeactivateContentSourceHandler deactivate = new DeactivateContentSourceHandler(sources, clock);
        ReactivateContentSourceHandler reactivate = new ReactivateContentSourceHandler(sources, clock);

        assertThat(deactivate.handle(new DeactivateContentSourceCommand(source.getId())).getValue().status())
                .isEqualTo(SourceStatus.INACTIVE);
        assertThat(deactivate.handle(new DeactivateContentSourceCommand(source.getId())).isSuccess()).isTrue();
        assertThat(reactivate.handle(new ReactivateContentSourceCommand(source.getId())).getValue().status())
                .isEqualTo(SourceStatus.ACTIVE);
    }

    @Test
    void ingestionCanBePausedAndResumed() {
        SetSourceIngestionEnabledHandler handler = new SetSourceIngestionEnabledHandler(sources, clock);

        Result<ContentSourceView> paused = handler.handle(new SetSourceIngestionEnabledCommand(source.getId(), false));
        assertThat(paused.getValue().ingestionEnabled()).isFalse();
        assertThat(paused.getValue().status()).isEqualTo(SourceStatus.ACTIVE);
        assertThat(paused.getMessages()).containsExactly("Ingestion paused.");

        assertThat(handler.handle(new SetSourceIngestionEnabledCommand(source.getId(), true)).getValue()
                .ingestionEnabled()).isTrue();
    }

    @Test
    void enabledFlagIsRequired() {
        SetSourceIngestionEnabledHandler handler = new SetSourceIngestionEnabledHandler(sources, clock);
        assertThat(handler.handle(new SetSourceIngestionEnabledCommand(source.getId(), null)).getErrorType())
                .isEqualTo(ErrorType.VALIDATION);
    }

    @Test
    void unknownOrMissingIdsAreReported() {
        DeactivateContentSourceHandler deactivate = new DeactivateContentSourceHandler(sources, clock);
        assertThat(deactivate.handle(new DeactivateContentSourceCommand(UUID.randomUUID())).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
        assertThat(deactivate.handle(new DeactivateContentSourceCommand(null)).getErrorType())
                .isEqualTo(ErrorType.VALIDATION);
    }

    @Test
    void getReturnsInactiveSourcesToo() {
        source.deactivate(NOW);
        GetContentSourceAdminHandler get = new GetContentSourceAdminHandler(sources);
        assertThat(get.handle(new GetContentSourceAdminQuery(source.getId())).getValue().status())
                .isEqualTo(SourceStatus.INACTIVE);
        assertThat(get.handle(new GetContentSourceAdminQuery(UUID.randomUUID())).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
    }
}
