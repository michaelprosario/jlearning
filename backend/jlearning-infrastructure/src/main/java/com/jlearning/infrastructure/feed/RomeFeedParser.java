package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.port.FeedInspector.FeedEntryPreview;
import com.jlearning.core.catalog.port.FeedInspector.FeedInspection;
import com.rometools.rome.feed.WireFeed;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.feed.synd.SyndFeedImpl;
import com.rometools.rome.io.WireFeedInput;
import com.rometools.rome.io.XmlReader;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Parses feed bytes with Rome and reports whether they are RSS, Atom, HTML or something else. */
@Component
public class RomeFeedParser {

    private static final int MAX_ERROR_LENGTH = 200;

    public FeedInspection parse(byte[] body, String contentType) {
        if (body == null || body.length == 0) {
            return new FeedInspection(null, FeedFormat.UNKNOWN, "empty response", null, null, List.of());
        }
        try {
            WireFeedInput input = new WireFeedInput();   // DOCTYPEs are rejected by default (XXE safe)
            WireFeed wire = input.build(new XmlReader(new ByteArrayInputStream(body)));
            FeedFormat format = formatOf(wire.getFeedType());
            if (format == FeedFormat.UNKNOWN) {
                return new FeedInspection(null, FeedFormat.UNKNOWN, "unsupported feed type " + wire.getFeedType(),
                        null, null, List.of());
            }
            SyndFeed feed = new SyndFeedImpl(wire);
            List<FeedEntryPreview> entries = feed.getEntries().stream().map(RomeFeedParser::preview).toList();
            return new FeedInspection(null, format, null, plainText(feed.getTitle()),
                    plainText(feed.getDescription()), entries);
        } catch (Exception e) {
            if (looksLikeHtml(contentType, body)) {
                return new FeedInspection(null, FeedFormat.HTML, null, null, null, List.of());
            }
            return new FeedInspection(null, FeedFormat.UNKNOWN, shorten(e.getMessage()), null, null, List.of());
        }
    }

    static FeedFormat formatOf(String feedType) {
        if (feedType == null) {
            return FeedFormat.UNKNOWN;
        }
        if (feedType.startsWith("rss")) {
            return FeedFormat.RSS;
        }
        if (feedType.startsWith("atom")) {
            return FeedFormat.ATOM;
        }
        return FeedFormat.UNKNOWN;
    }

    private static FeedEntryPreview preview(SyndEntry entry) {
        Date date = entry.getPublishedDate() != null ? entry.getPublishedDate() : entry.getUpdatedDate();
        Instant published = date == null ? null : date.toInstant();
        return new FeedEntryPreview(plainText(entry.getTitle()), published, entry.getLink());
    }

    static boolean looksLikeHtml(String contentType, byte[] body) {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
            return true;
        }
        String head = new String(body, 0, Math.min(body.length, 1024), StandardCharsets.UTF_8)
                .stripLeading().toLowerCase(Locale.ROOT);
        return head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<html");
    }

    private static String plainText(String value) {
        if (value == null) {
            return null;
        }
        String text = Jsoup.parse(value).text().trim();
        return text.isEmpty() ? null : text;
    }

    private static String shorten(String message) {
        if (message == null) {
            return "unreadable content";
        }
        String oneLine = message.replaceAll("\\s+", " ").trim();
        return oneLine.length() > MAX_ERROR_LENGTH ? oneLine.substring(0, MAX_ERROR_LENGTH) + "…" : oneLine;
    }
}
