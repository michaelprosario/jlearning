package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.port.FeedInspector.FeedEntryPreview;
import com.jlearning.core.catalog.port.FeedInspector.FeedInspection;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RomeFeedParserTest {

    private final RomeFeedParser parser = new RomeFeedParser();

    private static byte[] sample(String name) throws IOException {
        try (InputStream in = RomeFeedParserTest.class.getResourceAsStream("/feeds/" + name)) {
            return in.readAllBytes();
        }
    }

    @Test
    void youTubeChannelFeedIsAtom() throws IOException {
        FeedInspection result = parser.parse(sample("youtube-channel.xml"), "text/xml");

        assertThat(result.format()).isEqualTo(FeedFormat.ATOM);
        assertThat(result.title()).isEqualTo("Java Talks");
        assertThat(result.entries()).extracting(FeedEntryPreview::title)
                .containsExactly("Virtual Threads in Practice", "Records and Sealed Types");
        assertThat(result.entries().get(0).publishedAt()).isEqualTo(Instant.parse("2026-11-20T15:00:00Z"));
        assertThat(result.entries().get(0).link()).isEqualTo("https://www.youtube.com/watch?v=vid00000001");
    }

    @Test
    void rssWithITunesTagsIsRssAndDescriptionHtmlIsStripped() throws IOException {
        FeedInspection result = parser.parse(sample("rss-itunes.xml"), "application/rss+xml");

        assertThat(result.format()).isEqualTo(FeedFormat.RSS);
        assertThat(result.title()).isEqualTo("Software Engineering Radio");
        assertThat(result.description()).isEqualTo("The podcast for professional developers.");
        assertThat(result.entries()).hasSize(2);
        assertThat(result.entries().get(0).publishedAt()).isEqualTo(Instant.parse("2026-11-20T10:00:00Z"));
    }

    @Test
    void plainAtomFeedUsesUpdatedWhenPublishedIsMissing() throws IOException {
        FeedInspection result = parser.parse(sample("atom.xml"), "application/atom+xml");

        assertThat(result.format()).isEqualTo(FeedFormat.ATOM);
        assertThat(result.description()).isEqualTo("Audio about the web");
        assertThat(result.entries().get(0).publishedAt()).isEqualTo(Instant.parse("2026-11-22T18:30:02Z"));
    }

    @Test
    void malformedFeedIsUnknownWithAReadableError() throws IOException {
        FeedInspection result = parser.parse(sample("malformed.xml"), "application/rss+xml");

        assertThat(result.format()).isEqualTo(FeedFormat.UNKNOWN);
        assertThat(result.parseError()).isNotBlank().hasSizeLessThanOrEqualTo(201);
    }

    @Test
    void htmlPageIsDetected() throws IOException {
        assertThat(parser.parse(sample("page.html"), "text/html; charset=utf-8").format()).isEqualTo(FeedFormat.HTML);
        assertThat(parser.parse(sample("page.html"), null).format()).isEqualTo(FeedFormat.HTML);
    }

    @Test
    void doctypeDeclarationsAreRejectedSoExternalEntitiesAreNeverRead() throws IOException {
        FeedInspection result = parser.parse(sample("doctype-xxe.xml"), "application/rss+xml");

        assertThat(result.format()).isEqualTo(FeedFormat.UNKNOWN);
        assertThat(result.title()).isNull();
    }

    @Test
    void emptyBodyIsUnknown() {
        assertThat(parser.parse(new byte[0], null).format()).isEqualTo(FeedFormat.UNKNOWN);
        assertThat(parser.parse("not xml at all".getBytes(StandardCharsets.UTF_8), "text/plain").format())
                .isEqualTo(FeedFormat.UNKNOWN);
    }
}
