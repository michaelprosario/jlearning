package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;
import com.rometools.rome.feed.WireFeed;
import com.rometools.rome.feed.rss.Channel;
import org.springframework.stereotype.Component;

/** ING-03: RSS 2.0 feeds, including iTunes podcast tags. */
@Component
public class RssFeedProvider extends WireFeedProvider {

    private final FeedEntryMapper mapper;

    public RssFeedProvider(FeedDownloader downloader, WireFeedParser parser, FeedEntryMapper mapper) {
        super(downloader, parser);
        this.mapper = mapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.RSS;
    }

    @Override
    FeedEntryMapper.Mapped map(ContentSource source, WireFeed feed) throws FeedFetchException {
        if (!(feed instanceof Channel channel)) {
            throw new FeedFetchException("RSS feed declared but Atom found. Edit the source and change its type.");
        }
        return mapper.fromRss(channel);
    }
}
