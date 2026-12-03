package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.ingestion.port.FeedFetchResult.RejectedEntry;
import com.rometools.rome.feed.atom.Category;
import com.rometools.rome.feed.atom.Content;
import com.rometools.rome.feed.atom.Entry;
import com.rometools.rome.feed.atom.Feed;
import com.rometools.rome.feed.atom.Link;
import com.rometools.rome.feed.rss.Channel;
import com.rometools.rome.feed.rss.Enclosure;
import com.rometools.rome.feed.rss.Item;
import org.jdom2.Element;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Maps Rome's wire model to normalized {@link FeedEntry} values, following the field mapping in
 * ING-02 (YouTube) and ING-03 (RSS and Atom). An entry that can't be read is reported in
 * {@link Mapped#rejected()} and the rest of the feed is still imported.
 */
@Component
public class FeedEntryMapper {

    static final String WATCH_URL = "https://www.youtube.com/watch?v=";

    /** Entries ready to import, and the entries that couldn't be read (ADM-05 logs each one). */
    public record Mapped(List<FeedEntry> entries, List<RejectedEntry> rejected) {
    }

    /** ING-02 options. {@code now} decides whether a video is still upcoming. */
    public record YouTubeOptions(boolean skipShorts, boolean skipUpcoming, Instant now) {
    }

    // RSS 2.0, including iTunes podcast tags

    public Mapped fromRss(Channel channel) {
        return mapAll(channel.getItems(), this::fromRssItem, Item::getTitle,
                item -> item.getGuid() == null ? null : item.getGuid().getValue());
    }

    private Optional<FeedEntry> fromRssItem(Item item) {
        String title = FeedText.oneLine(item.getTitle());
        String link = item.getLink();
        Instant published = instant(item.getPubDate());
        String guid = item.getGuid() == null ? null : item.getGuid().getValue();
        String externalId = isBlank(guid) ? FeedEntry.fallbackExternalId(link, published, title) : guid.trim();
        if (externalId == null) {
            throw new IllegalArgumentException("it has no guid, link, date or title");
        }

        List<Element> extra = item.getForeignMarkup();
        String descriptionHtml = firstNonBlank(
                item.getDescription() == null ? null : item.getDescription().getValue(),
                item.getContent() == null ? null : item.getContent().getValue());
        String description = descriptionHtml != null
                ? FeedText.toSafeHtml(descriptionHtml)
                : FeedText.textToHtml(ForeignMarkup.text(extra, ForeignMarkup.ITUNES, "summary").orElse(null));

        List<String> tags = new ArrayList<>();
        item.getCategories().forEach(c -> tags.add(c.getValue()));
        ForeignMarkup.text(extra, ForeignMarkup.ITUNES, "keywords")
                .ifPresent(k -> tags.addAll(Arrays.asList(k.split(","))));

        return Optional.of(new FeedEntry(externalId, title, description, FeedText.plainText(description), published,
                rssPlayback(item.getEnclosures()), link,
                ForeignMarkup.attribute(extra, ForeignMarkup.ITUNES, "image", "href").orElse(null),
                parseDuration(ForeignMarkup.text(extra, ForeignMarkup.ITUNES, "duration").orElse(null)),
                FeedEntry.normalizeTags(tags)));
    }

    /** The first audio or video enclosure; otherwise link only. */
    private static Playback rssPlayback(List<Enclosure> enclosures) {
        return enclosures.stream()
                .filter(e -> Playback.isMedia(e.getUrl(), e.getType()))
                .findFirst()
                .map(e -> Playback.enclosure(e.getUrl(), e.getType(), e.getLength()))
                .orElseGet(Playback::linkOnly);
    }

    // Atom 1.0

    public Mapped fromAtom(Feed feed) {
        return mapAll(feed.getEntries(), this::fromAtomEntry, Entry::getTitle, Entry::getId);
    }

    private Optional<FeedEntry> fromAtomEntry(Entry entry) {
        String title = atomTitle(entry);
        String link = alternateLink(entry);
        Instant published = instant(entry.getPublished() != null ? entry.getPublished() : entry.getUpdated());
        String externalId = isBlank(entry.getId())
                ? FeedEntry.fallbackExternalId(link, published, title)
                : entry.getId().trim();
        if (externalId == null) {
            throw new IllegalArgumentException("it has no id, link, date or title");
        }

        Content body = entry.getSummary() != null && !isBlank(entry.getSummary().getValue())
                ? entry.getSummary()
                : entry.getContents().stream().filter(c -> !isBlank(c.getValue())).findFirst().orElse(null);
        String description = atomHtml(body);

        List<String> tags = entry.getCategories().stream().map(FeedEntryMapper::categoryName).toList();

        return Optional.of(new FeedEntry(externalId, title, description, FeedText.plainText(description), published,
                atomPlayback(entry.getOtherLinks()), link, mediaThumbnail(entry.getForeignMarkup()), null,
                FeedEntry.normalizeTags(tags)));
    }

    private static Playback atomPlayback(List<Link> links) {
        return links.stream()
                .filter(l -> "enclosure".equalsIgnoreCase(l.getRel()))
                .filter(l -> Playback.isMedia(href(l), l.getType()))
                .findFirst()
                .map(l -> Playback.enclosure(href(l), l.getType(), l.getLength()))
                .orElseGet(Playback::linkOnly);
    }

    // YouTube (Atom with yt: and media: extensions)

    public Mapped fromYouTube(Feed feed, YouTubeOptions options) {
        return mapAll(feed.getEntries(), e -> fromYouTubeEntry(e, options), Entry::getTitle,
                e -> ForeignMarkup.text(e.getForeignMarkup(), ForeignMarkup.YOUTUBE, "videoId").orElse(e.getId()));
    }

    private Optional<FeedEntry> fromYouTubeEntry(Entry entry, YouTubeOptions options) {
        List<Element> extra = entry.getForeignMarkup();
        String videoId = ForeignMarkup.text(extra, ForeignMarkup.YOUTUBE, "videoId")
                .or(() -> Optional.ofNullable(entry.getId())
                        .filter(id -> id.startsWith("yt:video:"))
                        .map(id -> id.substring("yt:video:".length())))
                .orElseThrow(() -> new IllegalArgumentException("it has no video ID"));
        Playback playback = Playback.youTube(videoId);
        if (playback.youtubeVideoId() == null) {
            throw new IllegalArgumentException("its video ID is not valid");
        }

        String link = alternateLink(entry);
        if (options.skipShorts() && link != null && link.contains("/shorts/")) {
            return Optional.empty();
        }
        Instant published = instant(entry.getPublished() != null ? entry.getPublished() : entry.getUpdated());
        if (options.skipUpcoming() && published != null && published.isAfter(options.now())) {
            return Optional.empty();
        }

        Optional<Element> group = ForeignMarkup.find(extra, ForeignMarkup.MEDIA, "group");
        String text = ForeignMarkup.child(group, ForeignMarkup.MEDIA, "description").map(Element::getText).orElse(null);
        String description = FeedText.textToHtml(text);

        return Optional.of(new FeedEntry(playback.youtubeVideoId(), atomTitle(entry), description,
                FeedText.plainText(description), published, playback,
                link != null ? link : WATCH_URL + playback.youtubeVideoId(), mediaThumbnail(extra), null, Set.of()));
    }

    // Shared helpers

    /**
     * @param rawId the entry's ID as the feed gave it (guid, id or video ID), used only to identify a
     *              rejected entry in the ingestion log
     */
    private static <T> Mapped mapAll(List<T> raw, Function<T, Optional<FeedEntry>> map, Function<T, String> title,
                                     Function<T, String> rawId) {
        List<FeedEntry> entries = new ArrayList<>();
        List<RejectedEntry> rejected = new ArrayList<>();
        for (T item : raw) {
            try {
                map.apply(item).ifPresent(entries::add);
            } catch (RuntimeException e) {
                rejected.add(new RejectedEntry(safely(rawId, item), FeedText.oneLine(safely(title, item)),
                        e.getMessage()));
            }
        }
        return new Mapped(entries, rejected);
    }

    /** Reading details of an entry that already failed must not fail again. */
    private static <T> String safely(Function<T, String> read, T item) {
        try {
            return read.apply(item);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String atomTitle(Entry entry) {
        Content titleEx = entry.getTitleEx();
        String type = titleEx == null || titleEx.getType() == null ? "text" : titleEx.getType().toLowerCase(Locale.ROOT);
        String raw = entry.getTitle();
        return type.contains("html") ? FeedText.plainText(raw) : FeedText.oneLine(raw);
    }

    /** Atom text constructs: {@code text} is escaped, {@code html} and {@code xhtml} are sanitized. */
    private static String atomHtml(Content content) {
        if (content == null) {
            return null;
        }
        String type = content.getType() == null ? "text" : content.getType().toLowerCase(Locale.ROOT);
        return type.contains("html") ? FeedText.toSafeHtml(content.getValue()) : FeedText.textToHtml(content.getValue());
    }

    private static String alternateLink(Entry entry) {
        return entry.getAlternateLinks().stream().map(FeedEntryMapper::href).filter(h -> !isBlank(h)).findFirst()
                .orElse(null);
    }

    private static String href(Link link) {
        return link.getHrefResolved() != null ? link.getHrefResolved() : link.getHref();
    }

    /** {@code <media:thumbnail>} directly on the entry or inside {@code <media:group>}. */
    private static String mediaThumbnail(List<Element> extra) {
        Optional<String> direct = ForeignMarkup.attribute(extra, ForeignMarkup.MEDIA, "thumbnail", "url");
        if (direct.isPresent()) {
            return direct.get();
        }
        return ForeignMarkup.child(ForeignMarkup.find(extra, ForeignMarkup.MEDIA, "group"), ForeignMarkup.MEDIA,
                "thumbnail").map(e -> e.getAttributeValue("url")).orElse(null);
    }

    /** {@code <itunes:duration>}: seconds ("3540"), "MM:SS" or "HH:MM:SS". Null when unreadable. */
    static Duration parseDuration(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String[] parts = raw.trim().split(":");
        if (parts.length > 3) {
            return null;
        }
        long seconds = 0;
        try {
            for (String part : parts) {
                long value = (long) Double.parseDouble(part.trim());
                if (value < 0) {
                    return null;
                }
                seconds = seconds * 60 + value;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return seconds == 0 ? null : Duration.ofSeconds(seconds);
    }

    private static Instant instant(Date date) {
        return date == null ? null : date.toInstant();
    }

    private static String firstNonBlank(String a, String b) {
        return !isBlank(a) ? a : (!isBlank(b) ? b : null);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String categoryName(Category c) {
        return isBlank(c.getTerm()) ? c.getLabel() : c.getTerm();
    }
}
