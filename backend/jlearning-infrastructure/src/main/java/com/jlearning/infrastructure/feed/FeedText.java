package com.jlearning.infrastructure.feed;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;
import org.jsoup.safety.Safelist;

import java.util.regex.Pattern;

/**
 * Turns feed text into what is stored (ING-03 "feed HTML is sanitized before it's stored"): HTML is
 * cleaned to a small safe subset (no scripts, styles, iframes, event handlers or non-http links),
 * and plain text is escaped with line breaks kept.
 */
final class FeedText {

    /** Raw descriptions are cut to this many characters before cleaning; jsoup closes any cut tag. */
    static final int MAX_RAW_LENGTH = 50_000;
    private static final Pattern HAS_TAG = Pattern.compile("<[a-zA-Z/!][^>]*>");
    private static final Document.OutputSettings COMPACT = new Document.OutputSettings().prettyPrint(false);

    private FeedText() {
    }

    /** Safe HTML for a value that may be HTML or plain text. Null when there is nothing to show. */
    static String toSafeHtml(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String raw = value.length() > MAX_RAW_LENGTH ? value.substring(0, MAX_RAW_LENGTH) : value;
        String html = HAS_TAG.matcher(raw).find() ? clean(raw) : textToHtml(raw);
        return html.isBlank() ? null : html.trim();
    }

    /** Escapes plain text as HTML, keeping its line breaks. */
    static String textToHtml(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String raw = text.length() > MAX_RAW_LENGTH ? text.substring(0, MAX_RAW_LENGTH) : text;
        return Entities.escape(raw.strip()).replaceAll("\\r?\\n", "<br>");
    }

    /** The visible text of some HTML, on one line. */
    static String plainText(String html) {
        if (html == null || html.isBlank()) {
            return null;
        }
        String text = Jsoup.parse(html).text().trim();
        return text.isEmpty() ? null : text;
    }

    /** Trims and collapses whitespace in a title. */
    static String oneLine(String value) {
        return value == null ? null : value.replaceAll("\\s+", " ").trim();
    }

    private static String clean(String html) {
        return Jsoup.clean(html, "", Safelist.basic(), COMPACT);
    }
}
