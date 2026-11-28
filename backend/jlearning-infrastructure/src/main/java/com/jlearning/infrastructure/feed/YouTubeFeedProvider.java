package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.infrastructure.ingestion.IngestionProperties;
import com.rometools.rome.feed.WireFeed;
import com.rometools.rome.feed.atom.Feed;
import org.springframework.stereotype.Component;

/**
 * ING-02: YouTube channels and playlists through YouTube's public Atom feeds, which need no API key
 * (NFR-10) but only list the 15 newest videos.
 */
@Component
public class YouTubeFeedProvider extends WireFeedProvider {

    private final FeedEntryMapper mapper;
    private final IngestionProperties.YouTube options;
    private final Clock clock;

    public YouTubeFeedProvider(FeedDownloader downloader, WireFeedParser parser, FeedEntryMapper mapper,
                               IngestionProperties properties, Clock clock) {
        super(downloader, parser);
        this.mapper = mapper;
        this.options = properties.youtube();
        this.clock = clock;
    }

    @Override
    public boolean supports(SourceType type) {
        return type.isYouTube();
    }

    @Override
    FeedEntryMapper.Mapped map(ContentSource source, WireFeed feed) throws FeedFetchException {
        if (!(feed instanceof Feed atom)) {
            throw new FeedFetchException("YouTube returned an unexpected feed format.");
        }
        return mapper.fromYouTube(atom,
                new FeedEntryMapper.YouTubeOptions(options.skipShorts(), options.skipUpcoming(), clock.now()));
    }
}
