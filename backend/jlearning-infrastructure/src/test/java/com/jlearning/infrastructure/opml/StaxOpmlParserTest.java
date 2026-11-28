package com.jlearning.infrastructure.opml;

import com.jlearning.core.catalog.port.OpmlParser.OpmlDocument;
import com.jlearning.core.catalog.port.OpmlParser.OpmlOutline;
import com.jlearning.core.catalog.port.OpmlParser.OpmlParseException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StaxOpmlParserTest {

    private final StaxOpmlParser parser = new StaxOpmlParser();

    private static String sample(String name) {
        try (InputStream in = StaxOpmlParserTest.class.getResourceAsStream("/opml/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void readsAPodcastAppExport() {
        OpmlDocument document = parser.parse(sample("podcast-app-export.opml"));

        assertThat(document.title()).isEqualTo("Podcast subscriptions");
        assertThat(document.outlines()).containsExactly(
                new OpmlOutline("Java Pub House", null, "https://example.com/javapubhouse.xml",
                        "https://example.com/", "rss", null),
                new OpmlOutline("Software Engineering Radio", "SE Radio", "https://seradio.example.org/feed",
                        null, "rss", "Episodes & interviews"));
    }

    @Test
    void flattensNestedFoldersAndMatchesAttributeNamesIgnoringCase() {
        OpmlDocument document = parser.parse(sample("nested-folders.opml"));

        assertThat(document.title()).isEqualTo("Curated tech");
        assertThat(document.outlines()).extracting(OpmlOutline::xmlUrl).containsExactly(
                "https://inside.java/feed.xml", "https://talkingkotlin.example.com/rss", null);
        assertThat(document.outlines().get(1).title()).isEqualTo("Talking Kotlin");
    }

    @Test
    void aBlankXmlUrlIsStillReportedSoTheAdminSeesIt() {
        OpmlDocument document = parser.parse(sample("nested-folders.opml"));

        assertThat(document.outlines().get(2).text()).isEqualTo("Blank feed");
        assertThat(document.outlines().get(2).xmlUrl()).isNull();
    }

    @Test
    void readsYouTubeSubscriptionsWithoutAHead() {
        OpmlDocument document = parser.parse(sample("youtube-subscriptions.opml"));

        assertThat(document.title()).isNull();
        assertThat(document.outlines()).extracting(OpmlOutline::title).containsExactly("Devoxx", "Spring I/O");
    }

    @Test
    void rejectsADoctypeWithoutResolvingEntities() {
        assertThatThrownBy(() -> parser.parse(sample("xxe.opml")))
                .isInstanceOf(OpmlParseException.class)
                .hasMessageNotContaining("root:");
    }

    @Test
    void requiresABody() {
        assertThatThrownBy(() -> parser.parse(sample("no-body.opml")))
                .isInstanceOf(OpmlParseException.class)
                .hasMessage("no <body> element was found.");
    }

    @Test
    void requiresAnOpmlRoot() {
        assertThatThrownBy(() -> parser.parse("<rss version=\"2.0\"><channel/></rss>"))
                .isInstanceOf(OpmlParseException.class)
                .hasMessage("the root element is <rss>, not <opml>.");
    }

    @Test
    void malformedXmlReportsWhereItBroke() {
        assertThatThrownBy(() -> parser.parse(sample("malformed.opml")))
                .isInstanceOf(OpmlParseException.class)
                .hasMessageStartingWith("Line ");
    }

    @Test
    void plainTextIsNotOpml() {
        assertThatThrownBy(() -> parser.parse("just some text"))
                .isInstanceOf(OpmlParseException.class);
    }

    @Test
    void capsNestingDepth() {
        String deep = "<outline text=\"f\">".repeat(StaxOpmlParser.MAX_DEPTH + 1)
                + "</outline>".repeat(StaxOpmlParser.MAX_DEPTH + 1);

        assertThatThrownBy(() -> parser.parse("<opml><body>" + deep + "</body></opml>"))
                .isInstanceOf(OpmlParseException.class)
                .hasMessageContaining("nested");
    }

    @Test
    void capsTheNumberOfOutlines() {
        String many = "<outline text=\"f\"/>".repeat(StaxOpmlParser.MAX_OUTLINES + 1);

        assertThatThrownBy(() -> parser.parse("<opml><body>" + many + "</body></opml>"))
                .isInstanceOf(OpmlParseException.class)
                .hasMessageContaining("more than");
    }

    @Test
    void outlinesInTheHeadAreIgnored() {
        OpmlDocument document = parser.parse(
                "<opml><head><outline xmlUrl=\"https://x.example.com/\"/></head><body/></opml>");

        assertThat(document.outlines()).isEmpty();
    }
}
