package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.PlaybackKind;
import com.rometools.rome.feed.atom.Feed;
import com.rometools.rome.feed.rss.Channel;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** NFR-09: the field mappings of ING-02 and ING-03, against saved sample feeds. */
class FeedEntryMapperTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");

    private final WireFeedParser parser = new WireFeedParser();
    private final FeedEntryMapper mapper = new FeedEntryMapper();

    private Object parse(String name) throws Exception {
        try (InputStream in = FeedEntryMapperTest.class.getResourceAsStream("/feeds/" + name)) {
            return parser.parse(in.readAllBytes(), "application/xml");
        }
    }

    private FeedEntryMapper.Mapped youTube(String name, boolean skipShorts, boolean skipUpcoming) throws Exception {
        return mapper.fromYouTube((Feed) parse(name), new FeedEntryMapper.YouTubeOptions(skipShorts, skipUpcoming, NOW));
    }

    // ING-02

    @Test
    void youTubeEntriesMapToEmbeddedVideos() throws Exception {
        FeedEntryMapper.Mapped mapped = youTube("youtube-channel.xml", true, true);

        assertThat(mapped.rejected()).isEmpty();
        FeedEntry first = mapped.entries().get(0);
        assertThat(first.externalId()).isEqualTo("vid00000001");
        assertThat(first.title()).isEqualTo("Virtual Threads in Practice");
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-11-20T15:00:00Z"));
        assertThat(first.playback().kind()).isEqualTo(PlaybackKind.YOUTUBE_EMBED);
        assertThat(first.playback().embedUrl()).isEqualTo("https://www.youtube.com/embed/vid00000001");
        assertThat(first.playback().mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(first.originalUrl()).isEqualTo("https://www.youtube.com/watch?v=vid00000001");
        assertThat(first.thumbnailUrl()).isEqualTo("https://i1.ytimg.com/vi/vid00000001/hqdefault.jpg");
        assertThat(first.descriptionText()).isEqualTo("How virtual threads change server code.");
        assertThat(mapped.entries()).hasSize(2);
    }

    @Test
    void shortsAndUpcomingVideosAreSkippedByDefault() throws Exception {
        FeedEntryMapper.Mapped mapped = youTube("youtube-shorts.xml", true, true);

        assertThat(mapped.entries()).extracting(FeedEntry::externalId).containsExactly("regular0001");
        assertThat(mapped.entries().get(0).originalUrl()).isEqualTo("https://www.youtube.com/watch?v=regular0001");
        assertThat(mapped.rejected()).singleElement().satisfies(r -> {
            assertThat(r.title()).isEqualTo("Not a video");
            assertThat(r.externalId()).isEqualTo("tag:example.com,2026:broken");
            assertThat(r.message()).isEqualTo("Entry \"Not a video\" was skipped because it has no video ID.");
        });
    }

    @Test
    void shortsAndUpcomingVideosCanBeKept() throws Exception {
        assertThat(youTube("youtube-shorts.xml", false, false).entries()).extracting(FeedEntry::externalId)
                .containsExactly("short000001", "future00001", "regular0001");
    }

    // ING-03 RSS

    @Test
    void rssItemsMapGuidEnclosureDurationAndKeywords() throws Exception {
        FeedEntryMapper.Mapped mapped = mapper.fromRss((Channel) parse("rss-itunes.xml"));

        FeedEntry first = mapped.entries().get(0);
        assertThat(first.externalId()).isEqualTo("urn:uuid:ep600");
        assertThat(first.title()).isEqualTo("Episode 600: Clean Architecture in Practice");
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-11-20T10:00:00Z"));
        assertThat(first.description()).isEqualTo("We discuss layering.");
        assertThat(first.playback().enclosureUrl()).isEqualTo("https://cdn.example.com/ep600.mp3");
        assertThat(first.playback().mimeType()).isEqualTo("audio/mpeg");
        assertThat(first.playback().lengthBytes()).isEqualTo(58212345L);
        assertThat(first.playback().mediaType()).isEqualTo(MediaType.AUDIO);
        assertThat(first.duration()).isEqualTo(Duration.ofMinutes(59));
        assertThat(first.tags()).containsExactly("architecture", "java");
        assertThat(first.originalUrl()).isEqualTo("https://example.com/episodes/600");
        assertThat(mapped.entries()).hasSize(2);
    }

    @Test
    void rssEdgeCases() throws Exception {
        FeedEntryMapper.Mapped mapped = mapper.fromRss((Channel) parse("rss-edge-cases.xml"));

        assertThat(mapped.entries()).hasSize(3);
        assertThat(mapped.rejected()).singleElement().satisfies(r -> {
            assertThat(r.externalId()).isNull();
            assertThat(r.message()).isEqualTo("An entry was skipped because it has no guid, link, date or title.");
        });

        FeedEntry noGuid = mapped.entries().get(0);
        assertThat(noGuid.externalId()).isEqualTo(FeedEntry.fallbackExternalId(
                "https://example.com/episodes/no-guid", Instant.parse("2026-11-16T08:00:00Z"), "No guid here"));
        assertThat(noGuid.playback().enclosureUrl()).as("first audio/video enclosure wins")
                .isEqualTo("https://cdn.example.com/no-guid.mp4");
        assertThat(noGuid.playback().mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(noGuid.duration()).isEqualTo(Duration.ofSeconds(3723));
        assertThat(noGuid.tags()).containsExactly("engineering");
        assertThat(noGuid.thumbnailUrl()).isEqualTo("https://cdn.example.com/art.jpg");
        assertThat(noGuid.description())
                .contains("Hello", "href=\"https://example.com/notes\"")
                .doesNotContain("script", "onclick", "javascript", "iframe", "alert");

        FeedEntry contentOnly = mapped.entries().get(1);
        assertThat(contentOnly.description()).contains("<li>One</li>").doesNotContain("<h2>");
        assertThat(contentOnly.descriptionText()).isEqualTo("Show notes One");
        assertThat(contentOnly.playback().kind()).isEqualTo(PlaybackKind.LINK_ONLY);
        assertThat(contentOnly.publishedAt()).isNull();

        FeedEntry summaryOnly = mapped.entries().get(2);
        assertThat(summaryOnly.description()).isEqualTo("Line one<br>Line two &amp; more");
        assertThat(summaryOnly.originalUrl()).as("javascript: links are dropped").isNull();
        assertThat(summaryOnly.playback().mimeType()).as("guessed from .m4a").isEqualTo("audio/mp4");
    }

    // ING-03 Atom

    @Test
    void atomEntriesMapIdEnclosureAndAlternateLink() throws Exception {
        FeedEntryMapper.Mapped mapped = mapper.fromAtom((Feed) parse("atom.xml"));

        FeedEntry entry = mapped.entries().get(0);
        assertThat(entry.externalId()).isEqualTo("urn:uuid:1225c695-cfb8-4ebb-aaaa-80da344efa6a");
        assertThat(entry.title()).isEqualTo("Episode 12");
        assertThat(entry.publishedAt()).as("updated when published is missing")
                .isEqualTo(Instant.parse("2026-11-22T18:30:02Z"));
        assertThat(entry.description()).isEqualTo("Twelfth episode.");
        assertThat(entry.playback().enclosureUrl()).isEqualTo("https://example.org/12.mp3");
        assertThat(entry.playback().lengthBytes()).isEqualTo(1337L);
        assertThat(entry.originalUrl()).isEqualTo("https://example.org/12");
    }

    @Test
    void itunesDurations() {
        assertThat(FeedEntryMapper.parseDuration("3540")).isEqualTo(Duration.ofSeconds(3540));
        assertThat(FeedEntryMapper.parseDuration("59:00")).isEqualTo(Duration.ofMinutes(59));
        assertThat(FeedEntryMapper.parseDuration("01:02:03")).isEqualTo(Duration.ofSeconds(3723));
        assertThat(FeedEntryMapper.parseDuration("about an hour")).isNull();
        assertThat(FeedEntryMapper.parseDuration("1:2:3:4")).isNull();
        assertThat(FeedEntryMapper.parseDuration(null)).isNull();
    }
}
