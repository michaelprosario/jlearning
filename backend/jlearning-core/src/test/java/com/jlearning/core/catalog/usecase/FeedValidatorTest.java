package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.FeedInspector.FeedEntryPreview;
import com.jlearning.core.catalog.port.FeedInspector.FeedInspection;
import com.jlearning.core.catalog.port.YouTubeChannelResolver;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.support.StubFeedInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FeedValidatorTest {

    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String CHANNEL_FEED = "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL;
    private static final String RSS_URL = "https://example.com/rss.xml";
    private static final String ATOM_URL = "https://example.com/atom.xml";
    private static final String HTML_URL = "https://example.com/";

    private StubFeedInspector inspector;
    private YouTubeChannelResolver resolver;
    private FeedValidator validator;

    @BeforeEach
    void setUp() {
        inspector = new StubFeedInspector()
                .feed(CHANNEL_FEED, FeedFormat.ATOM, "Java Talks")
                .feed(RSS_URL, FeedFormat.RSS, "SE Radio")
                .feed(ATOM_URL, FeedFormat.ATOM, "Atom Cast")
                .respond(HTML_URL, new FeedInspection(null, FeedFormat.HTML, null, null, null, List.of()));
        resolver = mock(YouTubeChannelResolver.class);
        when(resolver.resolveChannelId(anyString())).thenReturn(Optional.empty());
        validator = new FeedValidator(inspector, resolver);
    }

    @Test
    void validRssFeedReturnsAPreview() {
        Result<ValidatedFeed> result = validator.validate("RSS", RSS_URL, false);

        assertThat(result.isSuccess()).isTrue();
        ValidatedFeed feed = result.getValue();
        assertThat(feed.sourceType()).isEqualTo(SourceType.RSS);
        assertThat(feed.typeDetected()).isFalse();
        assertThat(feed.feedLocator().value()).isEqualTo(RSS_URL);
        assertThat(feed.feedTitle()).isEqualTo("SE Radio");
        assertThat(feed.recentEntries()).hasSize(1);
        assertThat(inspector.fetched).containsExactly(RSS_URL);
    }

    @Test
    void youTubeChannelIdIsFetchedThroughItsPublicAtomFeed() {
        Result<ValidatedFeed> result = validator.validate("YOUTUBE_CHANNEL", CHANNEL, false);

        assertThat(result.getValue().feedLocator().value()).isEqualTo(CHANNEL);
        assertThat(result.getValue().feedLocator().resolvedFeedUrl()).isEqualTo(CHANNEL_FEED);
    }

    @Test
    void channelHandleUrlIsResolvedToAChannelId() {
        when(resolver.resolveChannelId("https://www.youtube.com/@javatalks")).thenReturn(Optional.of(CHANNEL));

        Result<ValidatedFeed> result = validator.validate("YOUTUBE_CHANNEL", "https://www.youtube.com/@javatalks", false);

        assertThat(result.getValue().feedLocator().value()).isEqualTo(CHANNEL);
    }

    @Test
    void unresolvableChannelUrlIsAFieldError() {
        Result<ValidatedFeed> result = validator.validate("YOUTUBE_CHANNEL", "https://www.youtube.com/@missing", false);

        assertThat(result.getValidationErrors())
                .containsExactly(new ValidationError("feedLocator", "Couldn't find a YouTube channel at this URL."));
        assertThat(inspector.fetched).isEmpty();
    }

    @Test
    void htmlPageIsRejectedWithAClearMessage() {
        Result<ValidatedFeed> result = validator.validate("RSS", HTML_URL, false);

        assertThat(result.getValidationErrors()).extracting(ValidationError::message)
                .containsExactly("URL returned HTML, not an RSS or Atom feed.");
    }

    @Test
    void declaredAtomButRssFoundIsReportedOnTheTypeField() {
        Result<ValidatedFeed> result = validator.validate("ATOM", RSS_URL, false);

        assertThat(result.getValidationErrors())
                .containsExactly(new ValidationError("sourceType", "Atom feed declared but RSS found."));
    }

    @Test
    void declaredRssButAtomFound() {
        Result<ValidatedFeed> result = validator.validate("RSS", ATOM_URL, false);

        assertThat(result.getValidationErrors()).extracting(ValidationError::message)
                .containsExactly("RSS feed declared but Atom found.");
    }

    @Test
    void autoDetectPicksTheTypeTheFeedActuallyIs() {
        assertThat(validator.validate(null, ATOM_URL, true).getValue().sourceType()).isEqualTo(SourceType.ATOM);
        assertThat(validator.validate("ATOM", RSS_URL, true).getValue().sourceType()).isEqualTo(SourceType.RSS);
        assertThat(validator.validate(null, RSS_URL, true).getValue().typeDetected()).isTrue();
        assertThat(validator.validate(null, CHANNEL, true).getValue().sourceType()).isEqualTo(SourceType.YOUTUBE_CHANNEL);
    }

    @Test
    void unreachableFeedIsAFieldError() {
        Result<ValidatedFeed> result = validator.validate("RSS", "https://example.com/missing.xml", false);

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).extracting(ValidationError::message)
                .containsExactly("Couldn't fetch the feed: HTTP 404");
    }

    @Test
    void malformedFeedIncludesTheParserDetail() {
        inspector.respond(RSS_URL, new FeedInspection(null, FeedFormat.UNKNOWN, "unexpected end of file",
                null, null, List.of()));

        Result<ValidatedFeed> result = validator.validate("RSS", RSS_URL, false);

        assertThat(result.getValidationErrors()).extracting(ValidationError::message)
                .containsExactly("URL did not return a valid RSS or Atom feed (unexpected end of file).");
    }

    @Test
    void typeIsRequiredUnlessAutoDetecting() {
        assertThat(validator.validate(null, RSS_URL, false).getValidationErrors())
                .extracting(ValidationError::field).containsExactly("sourceType");
        assertThat(validator.validate("PODCAST", RSS_URL, false).getValidationErrors())
                .extracting(ValidationError::field).containsExactly("sourceType");
    }

    @Test
    void autoDetectRejectsLocatorsThatAreNeitherUrlsNorYouTubeIds() {
        assertThat(validator.validate(null, "hello", true).getValidationErrors())
                .extracting(ValidationError::field).containsExactly("feedLocator");
    }

    @Test
    void previewShowsTheFiveNewestEntries() {
        List<FeedEntryPreview> entries = IntStream.rangeClosed(1, 8)
                .mapToObj(day -> new FeedEntryPreview("Day " + day,
                        Instant.parse("2026-11-0" + day + "T00:00:00Z"), null))
                .toList();
        inspector.respond(RSS_URL, new FeedInspection(null, FeedFormat.RSS, null, "t", "d", entries));

        List<FeedEntryPreview> preview = validator.validate("RSS", RSS_URL, false).getValue().recentEntries();

        assertThat(preview).extracting(FeedEntryPreview::title)
                .containsExactly("Day 8", "Day 7", "Day 6", "Day 5", "Day 4");
    }
}
