package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Each provider reads its own feed type, and every problem fails only that source with a clear message. */
class FeedProvidersTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");
    private static final String URL = "https://example.com/feed.xml";

    private FeedDownloader downloader;
    private RssFeedProvider rss;
    private AtomFeedProvider atom;
    private YouTubeFeedProvider youTube;

    @BeforeEach
    void setUp() {
        downloader = mock(FeedDownloader.class);
        WireFeedParser parser = new WireFeedParser();
        FeedEntryMapper mapper = new FeedEntryMapper();
        rss = new RssFeedProvider(downloader, parser, mapper);
        atom = new AtomFeedProvider(downloader, parser, mapper);
        youTube = new YouTubeFeedProvider(downloader, parser, mapper, IngestionProperties.defaults(), () -> NOW);
    }

    private static ContentSource source(SourceType type) {
        return ContentSource.create(UUID.randomUUID(), "Source", null, type, new FeedLocator(URL, URL), true, NOW);
    }

    private void serve(String sample, String contentType) throws Exception {
        byte[] bytes;
        try (InputStream in = FeedProvidersTest.class.getResourceAsStream("/feeds/" + sample)) {
            bytes = in.readAllBytes();
        }
        when(downloader.download(eq(URL), any()))
                .thenReturn(new FeedDownloader.Body(bytes, contentType, new HttpCacheHints("\"v1\"", null)));
    }

    @Test
    void eachProviderSupportsItsTypes() {
        assertThat(rss.supports(SourceType.RSS)).isTrue();
        assertThat(rss.supports(SourceType.ATOM)).isFalse();
        assertThat(atom.supports(SourceType.ATOM)).isTrue();
        assertThat(youTube.supports(SourceType.YOUTUBE_CHANNEL)).isTrue();
        assertThat(youTube.supports(SourceType.YOUTUBE_PLAYLIST)).isTrue();
        assertThat(youTube.supports(SourceType.RSS)).isFalse();
    }

    @Test
    void anRssFeedIsFetchedWithItsNewCacheHints() throws Exception {
        serve("rss-itunes.xml", "application/rss+xml");

        FeedFetchResult.Fetched result = (FeedFetchResult.Fetched) rss.fetch(source(SourceType.RSS));

        assertThat(result.entries()).hasSize(2);
        assertThat(result.cacheHints().etag()).isEqualTo("\"v1\"");
    }

    @Test
    void youTubeAndAtomFeedsAreRead() throws Exception {
        serve("youtube-channel.xml", "text/xml");
        assertThat(((FeedFetchResult.Fetched) youTube.fetch(source(SourceType.YOUTUBE_CHANNEL))).entries()).hasSize(2);

        serve("atom.xml", "application/atom+xml");
        assertThat(((FeedFetchResult.Fetched) atom.fetch(source(SourceType.ATOM))).entries()).hasSize(1);
    }

    @Test
    void aFeedOfTheWrongTypeFailsWithAClearMessage() throws Exception {
        serve("atom.xml", "application/atom+xml");
        assertThat(rss.fetch(source(SourceType.RSS)))
                .isEqualTo(new FeedFetchResult.Failed("RSS feed declared but Atom found. Edit the source and change its type."));

        serve("rss-itunes.xml", "application/rss+xml");
        assertThat(((FeedFetchResult.Failed) atom.fetch(source(SourceType.ATOM))).error())
                .startsWith("Atom feed declared but RSS found");
    }

    @Test
    void malformedFeedsAndHtmlPagesFailOnlyThatSource() throws Exception {
        serve("malformed.xml", "application/rss+xml");
        assertThat(((FeedFetchResult.Failed) rss.fetch(source(SourceType.RSS))).error())
                .startsWith("The feed could not be read: ");

        serve("page.html", "text/html");
        assertThat(rss.fetch(source(SourceType.RSS)))
                .isEqualTo(new FeedFetchResult.Failed("URL returned HTML, not an RSS or Atom feed."));
    }

    @Test
    void notModifiedAndFetchErrorsPassThrough() throws Exception {
        when(downloader.download(eq(URL), any())).thenReturn(new FeedDownloader.NotModified(HttpCacheHints.none()));
        assertThat(rss.fetch(source(SourceType.RSS))).isInstanceOf(FeedFetchResult.NotModified.class);

        when(downloader.download(eq(URL), any())).thenThrow(new FeedFetchException("HTTP 404 fetching feed"));
        assertThat(rss.fetch(source(SourceType.RSS))).isEqualTo(new FeedFetchResult.Failed("HTTP 404 fetching feed"));
    }
}
