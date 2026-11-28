package com.jlearning.infrastructure.feed;

import com.rometools.rome.feed.WireFeed;
import com.rometools.rome.io.WireFeedInput;
import com.rometools.rome.io.XmlReader;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;

/**
 * Parses downloaded bytes into Rome's wire model: {@link com.rometools.rome.feed.rss.Channel} for
 * RSS, {@link com.rometools.rome.feed.atom.Feed} for Atom. DOCTYPEs are rejected (XXE safe).
 */
@Component
public class WireFeedParser {

    public WireFeed parse(byte[] body, String contentType) throws FeedFetchException {
        if (body == null || body.length == 0) {
            throw new FeedFetchException("The feed was empty.");
        }
        try {
            return new WireFeedInput().build(new XmlReader(new ByteArrayInputStream(body)));
        } catch (Exception e) {
            if (RomeFeedParser.looksLikeHtml(contentType, body)) {
                throw new FeedFetchException("URL returned HTML, not an RSS or Atom feed.");
            }
            String detail = e.getMessage() == null ? "unreadable content" : FeedText.oneLine(e.getMessage());
            if (detail.length() > 200) {
                detail = detail.substring(0, 200) + "…";
            }
            throw new FeedFetchException("The feed could not be read: " + detail);
        }
    }
}
