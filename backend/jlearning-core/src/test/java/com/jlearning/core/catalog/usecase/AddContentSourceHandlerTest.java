package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.catalog.port.NewSourceIngestion;
import com.jlearning.core.catalog.port.YouTubeChannelResolver;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import com.jlearning.core.support.SequentialIds;
import com.jlearning.core.support.StubFeedInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AddContentSourceHandlerTest {

    private static final String RSS_URL = "https://example.com/rss.xml";

    private InMemoryContentSourceRepository sources;
    private StubFeedInspector inspector;
    private FeedValidator feedValidator;
    private AddContentSourceHandler handler;
    private final List<UUID> ingestionRequests = new ArrayList<>();
    private NewSourceIngestion.Outcome ingestionOutcome = NewSourceIngestion.Outcome.STARTED;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        inspector = new StubFeedInspector().feed(RSS_URL, FeedFormat.RSS, "SE Radio");
        YouTubeChannelResolver resolver = url -> Optional.empty();
        feedValidator = new FeedValidator(inspector, resolver);
        NewSourceIngestion firstIngestion = id -> {
            ingestionRequests.add(id);
            return ingestionOutcome;
        };
        handler = new AddContentSourceHandler(sources, feedValidator, new SequentialIds(),
                new FixedClock(Instant.parse("2026-11-27T10:00:00Z")), firstIngestion);
    }

    private AddContentSourceCommand command(String name, String locator) {
        return new AddContentSourceCommand(name, "About software", "RSS", locator, null, false);
    }

    @Test
    void addsAnActiveSourceWithIngestionOnByDefault() {
        Result<ContentSourceView> result = handler.handle(command("SE Radio", RSS_URL));

        assertThat(result.isSuccess()).isTrue();
        ContentSourceView view = result.getValue();
        assertThat(view.sourceType()).isEqualTo(SourceType.RSS);
        assertThat(view.status()).isEqualTo(SourceStatus.ACTIVE);
        assertThat(view.ingestionEnabled()).isTrue();
        assertThat(view.feedLocator()).isEqualTo(RSS_URL);
        assertThat(sources.sources).hasSize(1);
    }

    @Test
    void canBeAddedWithIngestionDisabled() {
        Result<ContentSourceView> result = handler.handle(
                new AddContentSourceCommand("SE Radio", null, "RSS", RSS_URL, false, false));
        assertThat(result.getValue().ingestionEnabled()).isFalse();
    }

    @Test
    void nameIsRequiredAndCheckedBeforeFetchingTheFeed() {
        Result<ContentSourceView> result = handler.handle(command(" ", RSS_URL));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("name");
        assertThat(inspector.fetched).isEmpty();
    }

    @Test
    void nameIsUniqueIgnoringCase() {
        handler.handle(command("SE Radio", RSS_URL));
        inspector.feed("https://example.com/other.xml", FeedFormat.RSS, "Other");

        Result<ContentSourceView> result = handler.handle(command("se radio", "https://example.com/other.xml"));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("name");
    }

    @Test
    void theSameFeedCannotBeRegisteredTwiceEvenWrittenDifferently() {
        handler.handle(command("SE Radio", RSS_URL));

        Result<ContentSourceView> result = handler.handle(command("Copy", "HTTPS://EXAMPLE.com/rss.xml"));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("feedLocator");
    }

    @Test
    void invalidFeedIsNotSaved() {
        Result<ContentSourceView> result = handler.handle(command("Broken", "https://example.com/missing"));

        assertThat(result.isFailure()).isTrue();
        assertThat(sources.sources).isEmpty();
    }

    @Test
    void aUniqueIndexRaceBecomesAFieldError() {
        ContentSourceRepository racing = mock(ContentSourceRepository.class);
        when(racing.save(any())).thenThrow(new UniqueConstraintViolationException("feedLocator", null));
        AddContentSourceHandler racingHandler = new AddContentSourceHandler(racing, feedValidator,
                new SequentialIds(), new FixedClock(Instant.now()), NewSourceIngestion.NONE);

        Result<ContentSourceView> result = racingHandler.handle(command("SE Radio", RSS_URL));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("feedLocator");
    }

    @Test
    void addingASourceStartsItsFirstIngestion() {
        Result<ContentSourceView> result = handler.handle(command("SE Radio", RSS_URL));

        assertThat(ingestionRequests).containsExactly(result.getValue().id());
        assertThat(result.getMessages()).containsExactly("Content source added. Its first ingestion has started.");
    }

    @Test
    void whenAnotherRunIsInProgressTheSourceIsStillAddedAndTheAdminIsTold() {
        ingestionOutcome = NewSourceIngestion.Outcome.ALREADY_RUNNING;

        Result<ContentSourceView> result = handler.handle(command("SE Radio", RSS_URL));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessages().get(0)).contains("Another ingestion run is in progress");
    }

    @Test
    void aBatchImportCanAddWithoutStartingIngestion() {
        Result<ContentSourceView> result = handler.handle(
                new AddContentSourceCommand("SE Radio", null, null, RSS_URL, true, true, false));

        assertThat(result.isSuccess()).isTrue();
        assertThat(ingestionRequests).isEmpty();
        assertThat(result.getMessages())
                .containsExactly("Content source added. Its content will be imported in the next ingestion run.");
    }

    @Test
    void aPausedSourceIsNotIngested() {
        Result<ContentSourceView> result = handler.handle(
                new AddContentSourceCommand("SE Radio", null, "RSS", RSS_URL, false, false));

        assertThat(ingestionRequests).isEmpty();
        assertThat(result.getMessages().get(0)).contains("Ingestion is paused");
    }

    @Test
    void aFailureToStartIngestionDoesNotFailTheAdd() {
        handler = new AddContentSourceHandler(sources, feedValidator, new SequentialIds(),
                new FixedClock(Instant.now()), id -> {
                    throw new IllegalStateException("lock store down");
                });

        Result<ContentSourceView> result = handler.handle(command("SE Radio", RSS_URL));

        assertThat(result.isSuccess()).isTrue();
        assertThat(sources.sources).hasSize(1);
    }
}
