package com.jlearning.core.catalog.domain;

import com.jlearning.core.catalog.domain.FeedLocatorParser.Invalid;
import com.jlearning.core.catalog.domain.FeedLocatorParser.NeedsChannelLookup;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Parsed;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class FeedLocatorParserTest {

    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private final FeedLocatorParser parser = new FeedLocatorParser();

    @ParameterizedTest
    @ValueSource(strings = {
            CHANNEL,
            "https://www.youtube.com/channel/" + CHANNEL,
            "https://youtube.com/channel/" + CHANNEL + "/videos",
            "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL,
    })
    void parsesChannelIdsAndChannelUrls(String raw) {
        assertThat(parser.parse(SourceType.YOUTUBE_CHANNEL, raw)).isEqualTo(new Parsed(SourceType.YOUTUBE_CHANNEL,
                CHANNEL, "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://www.youtube.com/@SomeChannel", "https://www.youtube.com/c/Custom",
            "https://www.youtube.com/user/legacy"})
    void handleAndCustomUrlsNeedALookup(String raw) {
        assertThat(parser.parse(SourceType.YOUTUBE_CHANNEL, raw)).isInstanceOf(NeedsChannelLookup.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not a channel", "UCshort", "https://example.com/channel/" + CHANNEL,
            "https://www.youtube.com/watch?v=abc"})
    void rejectsThingsThatAreNotChannels(String raw) {
        assertThat(parser.parse(SourceType.YOUTUBE_CHANNEL, raw)).isInstanceOf(Invalid.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLxyz1234567890abc", "https://www.youtube.com/playlist?list=PLxyz1234567890abc",
            "https://www.youtube.com/watch?v=abc&list=PLxyz1234567890abc"})
    void parsesPlaylistIdsAndUrls(String raw) {
        assertThat(parser.parse(SourceType.YOUTUBE_PLAYLIST, raw)).isEqualTo(new Parsed(SourceType.YOUTUBE_PLAYLIST,
                "PLxyz1234567890abc", "https://www.youtube.com/feeds/videos.xml?playlist_id=PLxyz1234567890abc"));
    }

    @Test
    void rejectsAPlaylistUrlWithoutAList() {
        assertThat(parser.parse(SourceType.YOUTUBE_PLAYLIST, "https://www.youtube.com/watch?v=abc"))
                .isInstanceOf(Invalid.class);
    }

    @ParameterizedTest
    @CsvSource({
            "HTTPS://Example.COM/feed.xml#top, https://example.com/feed.xml",
            "http://example.com, http://example.com/",
            "https://example.com:8443/rss?x=1, https://example.com:8443/rss?x=1",
    })
    void normalizesFeedUrls(String raw, String expected) {
        assertThat(parser.parse(SourceType.RSS, raw)).isEqualTo(new Parsed(SourceType.RSS, expected, expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://example.com/feed", "example.com/feed", "file:///etc/passwd",
            "https://user:pass@example.com/feed", "https://exa mple.com"})
    void rejectsFeedUrlsThatAreNotAbsoluteHttp(String raw) {
        assertThat(parser.parse(SourceType.ATOM, raw)).isInstanceOf(Invalid.class);
    }

    @Test
    void blankLocatorIsInvalid() {
        assertThat(parser.parse(SourceType.RSS, "  ")).isEqualTo(new Invalid("Feed locator is required."));
    }

    @ParameterizedTest
    @CsvSource({
            CHANNEL + ", YOUTUBE_CHANNEL",
            "PLxyz1234567890abc, YOUTUBE_PLAYLIST",
            "https://www.youtube.com/@name, YOUTUBE_CHANNEL",
            "https://www.youtube.com/playlist?list=PLxyz1234567890abc, YOUTUBE_PLAYLIST",
    })
    void detectsYouTubeLocators(String raw, SourceType expected) {
        assertThat(parser.detectYouTubeType(raw)).contains(expected);
    }

    @Test
    void plainFeedUrlsAreNotYouTube() {
        assertThat(parser.detectYouTubeType("https://example.com/feed.xml")).isEmpty();
    }
}
