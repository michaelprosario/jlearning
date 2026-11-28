package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.ingestion.port.ContentFeedProvider;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.rometools.rome.feed.WireFeed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared flow for every feed type: conditional download, parse, map. Any problem becomes a
 * {@link FeedFetchResult.Failed} with a message an admin can act on, so one bad feed fails only
 * its own source (ING-03).
 */
abstract class WireFeedProvider implements ContentFeedProvider {

    private static final Logger log = LoggerFactory.getLogger(WireFeedProvider.class);

    private final FeedDownloader downloader;
    private final WireFeedParser parser;

    WireFeedProvider(FeedDownloader downloader, WireFeedParser parser) {
        this.downloader = downloader;
        this.parser = parser;
    }

    /** Maps a parsed feed; throws when the feed is not the kind this provider reads. */
    abstract FeedEntryMapper.Mapped map(ContentSource source, WireFeed feed) throws FeedFetchException;

    @Override
    public FeedFetchResult fetch(ContentSource source) {
        String url = source.getFeedLocator().resolvedFeedUrl();
        try {
            FeedDownloader.Download download = downloader.download(url, source.getCacheHints());
            if (download instanceof FeedDownloader.NotModified notModified) {
                return new FeedFetchResult.NotModified(notModified.cacheHints());
            }
            FeedDownloader.Body body = (FeedDownloader.Body) download;
            FeedEntryMapper.Mapped mapped = map(source, parser.parse(body.bytes(), body.contentType()));
            return new FeedFetchResult.Fetched(mapped.entries(), mapped.rejected(), body.cacheHints());
        } catch (FeedFetchException e) {
            log.info("Ingestion of '{}' ({}) failed: {}", source.getName(), url, e.getMessage());
            return new FeedFetchResult.Failed(e.getMessage());
        }
    }
}
