package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import com.jlearning.core.support.StubFeedInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UpdateContentSourceHandlerTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final String RSS_URL = "https://example.com/rss.xml";
    private static final String ATOM_URL = "https://example.com/atom.xml";

    private InMemoryContentSourceRepository sources;
    private StubFeedInspector inspector;
    private UpdateContentSourceHandler handler;
    private ContentSource existing;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        inspector = new StubFeedInspector()
                .feed(RSS_URL, FeedFormat.RSS, "SE Radio")
                .feed(ATOM_URL, FeedFormat.ATOM, "Atom");
        handler = new UpdateContentSourceHandler(sources,
                new FeedValidator(inspector, url -> Optional.empty()), new FixedClock(NOW));
        existing = sources.save(ContentSource.create(UUID.randomUUID(), "SE Radio", "old", SourceType.RSS,
                new FeedLocator(RSS_URL, RSS_URL), true, CREATED));
    }

    @Test
    void editingOnlyTheDetailsDoesNotRefetchTheFeed() {
        Result<ContentSourceView> result = handler.handle(new UpdateContentSourceCommand(existing.getId(),
                "Software Engineering Radio", "new", "RSS", RSS_URL, false, false));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().name()).isEqualTo("Software Engineering Radio");
        assertThat(result.getValue().description()).isEqualTo("new");
        assertThat(result.getValue().ingestionEnabled()).isFalse();
        assertThat(result.getValue().updatedAt()).isEqualTo(NOW);
        assertThat(inspector.fetched).isEmpty();
    }

    @Test
    void changingTheLocatorRevalidatesTheFeed() {
        Result<ContentSourceView> result = handler.handle(new UpdateContentSourceCommand(existing.getId(),
                "SE Radio", null, "ATOM", ATOM_URL, null, false));

        assertThat(result.getValue().sourceType()).isEqualTo(SourceType.ATOM);
        assertThat(result.getValue().feedLocator()).isEqualTo(ATOM_URL);
        assertThat(inspector.fetched).containsExactly(ATOM_URL);
    }

    @Test
    void changingTheTypeAloneRevalidatesAndCanFail() {
        Result<ContentSourceView> result = handler.handle(new UpdateContentSourceCommand(existing.getId(),
                "SE Radio", null, "ATOM", RSS_URL, null, false));

        assertThat(result.getValidationErrors()).extracting(ValidationError::message)
                .containsExactly("Atom feed declared but RSS found.");
        assertThat(sources.sources.get(existing.getId()).getType()).isEqualTo(SourceType.RSS);
    }

    @Test
    void cannotTakeAnotherSourcesName() {
        sources.save(ContentSource.create(UUID.randomUUID(), "Atom", null, SourceType.ATOM,
                new FeedLocator(ATOM_URL, ATOM_URL), true, CREATED));

        Result<ContentSourceView> result = handler.handle(new UpdateContentSourceCommand(existing.getId(),
                "ATOM", null, "RSS", RSS_URL, null, false));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("name");
    }

    @Test
    void unknownSourceIsNotFound() {
        Result<ContentSourceView> result = handler.handle(new UpdateContentSourceCommand(UUID.randomUUID(),
                "x", null, "RSS", RSS_URL, null, false));
        assertThat(result.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
    }

    @Test
    void concurrentEditIsAConflict() {
        ContentSourceRepository stale = mock(ContentSourceRepository.class);
        when(stale.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(stale.save(any())).thenThrow(new StaleEntityException("stale", null));
        UpdateContentSourceHandler staleHandler = new UpdateContentSourceHandler(stale,
                new FeedValidator(inspector, url -> Optional.empty()), new FixedClock(NOW));

        Result<ContentSourceView> result = staleHandler.handle(new UpdateContentSourceCommand(existing.getId(),
                "SE Radio", null, "RSS", RSS_URL, null, false));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.CONFLICT);
    }
}
