package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.FeedLocatorParser;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.OpmlParser;
import com.jlearning.core.catalog.port.OpmlParser.OpmlDocument;
import com.jlearning.core.catalog.port.OpmlParser.OpmlOutline;
import com.jlearning.core.catalog.port.OpmlParser.OpmlParseException;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class PreviewOpmlImportHandlerTest {

    private static final String CHANNEL_ID = "UCabcdefghijklmnopqrstuv";

    private InMemoryContentSourceRepository sources;
    private List<OpmlOutline> outlines;
    private RuntimeException parseFailure;
    private PreviewOpmlImportHandler handler;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        outlines = new ArrayList<>();
        parseFailure = null;
        OpmlParser parser = opml -> {
            if (parseFailure != null) {
                throw parseFailure;
            }
            return new OpmlDocument("My feeds", outlines);
        };
        handler = new PreviewOpmlImportHandler(parser, sources);
    }

    private static OpmlOutline feed(String title, String xmlUrl) {
        return new OpmlOutline(title, title, xmlUrl, null, "rss", null);
    }

    private Result<OpmlImportPreview> preview() {
        return handler.handle(new PreviewOpmlImportCommand("<opml/>"));
    }

    private void register(String name, SourceType type, String locator) {
        String feedUrl = type == SourceType.YOUTUBE_CHANNEL ? FeedLocatorParser.youTubeChannel(locator).feedUrl() : locator;
        sources.save(ContentSource.create(UUID.randomUUID(), name, null, type,
                new FeedLocator(locator, feedUrl), true, Instant.now()));
    }

    private List<OpmlRowStatus> statuses(Result<OpmlImportPreview> result) {
        return result.getValue().rows().stream().map(OpmlImportRow::status).toList();
    }

    @Test
    void listsEveryFeedAsReadyWhenNothingClashes() {
        outlines.add(feed("Java Pub House", "https://example.com/java.xml"));
        outlines.add(feed("Spring Office Hours", "https://example.com/spring.xml"));

        Result<OpmlImportPreview> result = preview();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().documentTitle()).isEqualTo("My feeds");
        assertThat(statuses(result)).containsExactly(OpmlRowStatus.READY, OpmlRowStatus.READY);
        assertThat(result.getValue().rows().get(1).index()).isEqualTo(1);
        assertThat(result.getValue().counts().ready()).isEqualTo(2);
        assertThat(result.getMessages()).containsExactly("Found 2 feeds: 2 ready to import.");
    }

    @Test
    void nameFallsBackFromTitleToTextToHost() {
        outlines.add(new OpmlOutline("Text name", "Title name", "https://a.example.com/1.xml", null, null, null));
        outlines.add(new OpmlOutline("Text only", null, "https://b.example.com/2.xml", null, null, null));
        outlines.add(new OpmlOutline(" ", null, "https://Feeds.Example.org/3.xml", null, null, null));

        List<String> names = preview().getValue().rows().stream().map(OpmlImportRow::name).toList();

        assertThat(names).containsExactly("Title name", "Text only", "feeds.example.org");
    }

    @Test
    void longNamesAndDescriptionsAreCut() {
        outlines.add(new OpmlOutline(null, "n".repeat(300), "https://example.com/a.xml", null, null, "d".repeat(3000)));

        OpmlImportRow row = preview().getValue().rows().get(0);

        assertThat(row.name()).hasSize(ContentSource.MAX_NAME_LENGTH);
        assertThat(row.description()).hasSize(ContentSource.MAX_DESCRIPTION_LENGTH);
    }

    @Test
    void entriesWithoutAUsableUrlAreInvalid() {
        outlines.add(feed("No URL", null));
        outlines.add(feed("FTP", "ftp://example.com/feed.xml"));
        outlines.add(feed("Bad YouTube", "https://www.youtube.com/feeds/videos.xml?user=someone"));

        Result<OpmlImportPreview> result = preview();

        assertThat(statuses(result)).containsOnly(OpmlRowStatus.INVALID);
        assertThat(result.getValue().rows()).allSatisfy(row -> assertThat(row.message()).isNotBlank());
        assertThat(result.getValue().counts().invalid()).isEqualTo(3);
    }

    @Test
    void youTubeFeedUrlsAreRecognisedAndMatchedByChannelId() {
        register("Existing channel", SourceType.YOUTUBE_CHANNEL, CHANNEL_ID);
        outlines.add(feed("Same channel", "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL_ID));
        outlines.add(feed("A playlist", "https://www.youtube.com/feeds/videos.xml?playlist_id=PLabcdefghijklmnop"));

        List<OpmlImportRow> rows = preview().getValue().rows();

        assertThat(rows.get(0).detectedType()).isEqualTo(SourceType.YOUTUBE_CHANNEL);
        assertThat(rows.get(0).status()).isEqualTo(OpmlRowStatus.ALREADY_REGISTERED);
        assertThat(rows.get(1).detectedType()).isEqualTo(SourceType.YOUTUBE_PLAYLIST);
        assertThat(rows.get(1).status()).isEqualTo(OpmlRowStatus.READY);
    }

    @Test
    void feedUrlsAreComparedAfterNormalisation() {
        register("SE Radio", SourceType.RSS, "https://example.com/rss.xml");
        outlines.add(feed("Software Engineering Radio", "HTTPS://Example.com/rss.xml#latest"));

        OpmlImportRow row = preview().getValue().rows().get(0);

        assertThat(row.status()).isEqualTo(OpmlRowStatus.ALREADY_REGISTERED);
        assertThat(row.detectedType()).isNull();
    }

    @Test
    void theSameFeedTwiceInTheFileIsADuplicateEvenWithADifferentName() {
        outlines.add(feed("First", "https://example.com/a.xml"));
        outlines.add(feed("Second", "https://EXAMPLE.com/a.xml"));

        OpmlImportRow second = preview().getValue().rows().get(1);

        assertThat(second.status()).isEqualTo(OpmlRowStatus.DUPLICATE_IN_FILE);
        assertThat(second.message()).contains("\"First\"");
    }

    @Test
    void duplicateInFileWinsOverAlreadyRegistered() {
        register("Existing", SourceType.RSS, "https://example.com/a.xml");
        outlines.add(feed("One", "https://example.com/a.xml"));
        outlines.add(feed("Two", "https://example.com/a.xml"));

        assertThat(statuses(preview()))
                .containsExactly(OpmlRowStatus.ALREADY_REGISTERED, OpmlRowStatus.DUPLICATE_IN_FILE);
    }

    @Test
    void aNameUsedByAnExistingSourceOrAnEarlierRowMustBeChanged() {
        register("Java Pub House", SourceType.RSS, "https://example.com/existing.xml");
        outlines.add(feed("java pub house", "https://example.com/new.xml"));
        outlines.add(feed("Kotlin Talk", "https://example.com/k1.xml"));
        outlines.add(feed("KOTLIN TALK", "https://example.com/k2.xml"));

        Result<OpmlImportPreview> result = preview();

        assertThat(statuses(result)).containsExactly(
                OpmlRowStatus.NAME_TAKEN, OpmlRowStatus.READY, OpmlRowStatus.NAME_TAKEN);
        assertThat(result.getValue().rows().get(2).message()).contains("earlier feed");
        assertThat(result.getMessages()).containsExactly("Found 3 feeds: 1 ready to import, 2 need a new name.");
    }

    @Test
    void anExcludedRowDoesNotReserveItsName() {
        register("Existing", SourceType.RSS, "https://example.com/a.xml");
        outlines.add(feed("Shared name", "https://example.com/a.xml"));
        outlines.add(feed("Shared name", "https://example.com/b.xml"));

        assertThat(statuses(preview()))
                .containsExactly(OpmlRowStatus.ALREADY_REGISTERED, OpmlRowStatus.READY);
    }

    @Test
    void opmlIsRequired() {
        Result<OpmlImportPreview> result = handler.handle(new PreviewOpmlImportCommand("  "));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).singleElement()
                .satisfies(e -> assertThat(e.field()).isEqualTo("opml"));
        assertThat(handler.handle(null).isFailure()).isTrue();
    }

    @Test
    void oversizedTextIsRejectedBeforeParsing() {
        parseFailure = new IllegalStateException("must not parse");

        Result<OpmlImportPreview> result = handler.handle(
                new PreviewOpmlImportCommand("x".repeat(PreviewOpmlImportHandler.MAX_OPML_CHARS + 1)));

        assertThat(result.getValidationErrors().get(0).message()).contains("too large");
    }

    @Test
    void atMostOneHundredFeedsCanBeImportedAtATime() {
        IntStream.range(0, 101).forEach(i -> outlines.add(feed("Feed " + i, "https://example.com/" + i + ".xml")));

        Result<OpmlImportPreview> result = preview();

        assertThat(result.isFailure()).isTrue();
        assertThat(result.getValidationErrors().get(0).message())
                .isEqualTo("This file has 101 feeds; import at most 100 at a time.");
    }

    @Test
    void aFileWithoutFeedsIsRejected() {
        assertThat(preview().getValidationErrors().get(0).message()).contains("doesn't contain any feeds");
    }

    @Test
    void parseErrorsBecomeAFieldError() {
        parseFailure = new OpmlParseException("Line 3, column 7: unexpected end of file.");

        Result<OpmlImportPreview> result = preview();

        assertThat(result.getValidationErrors()).singleElement().satisfies(e -> {
            assertThat(e.field()).isEqualTo("opml");
            assertThat(e.message()).isEqualTo("This isn't valid OPML: Line 3, column 7: unexpected end of file.");
        });
    }

    @Test
    void previewNeverSavesAnything() {
        outlines.add(feed("Java Pub House", "https://example.com/java.xml"));

        preview();

        assertThat(sources.saveCount).isZero();
    }
}
