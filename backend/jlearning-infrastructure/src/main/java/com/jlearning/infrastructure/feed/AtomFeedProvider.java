package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;
import com.rometools.rome.feed.WireFeed;
import com.rometools.rome.feed.atom.Feed;
import org.springframework.stereotype.Component;

/** ING-03: Atom 1.0 feeds. */
@Component
public class AtomFeedProvider extends WireFeedProvider {

    private final FeedEntryMapper mapper;

    public AtomFeedProvider(FeedDownloader downloader, WireFeedParser parser, FeedEntryMapper mapper) {
        super(downloader, parser);
        this.mapper = mapper;
    }

    @Override
    public boolean supports(SourceType type) {
        return type == SourceType.ATOM;
    }

    @Override
    FeedEntryMapper.Mapped map(ContentSource source, WireFeed feed) throws FeedFetchException {
        if (!(feed instanceof Feed atom)) {
            throw new FeedFetchException("Atom feed declared but RSS found. Edit the source and change its type.");
        }
        return mapper.fromAtom(atom);
    }
}
