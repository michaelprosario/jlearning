package com.jlearning.core.catalog.domain;

import com.jlearning.core.shared.Hashes;
import com.jlearning.core.shared.Strings;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One entry from a feed, normalized the same way for YouTube, RSS and Atom (ING-02, ING-03).
 * Feed providers build these; the constructor enforces limits so stored items stay bounded.
 *
 * @param description     sanitized HTML; providers must sanitize before building the entry
 * @param descriptionText the same description as plain text
 */
public record FeedEntry(String externalId, String title, String description, String descriptionText,
                        Instant publishedAt, Playback playback, String originalUrl, String thumbnailUrl,
                        Duration duration, Set<String> tags) {

    public static final int MAX_EXTERNAL_ID_LENGTH = 512;
    public static final int MAX_TITLE_LENGTH = 500;
    public static final int MAX_TAGS = 25;
    public static final int MAX_TAG_LENGTH = 50;
    public static final String UNTITLED = "Untitled episode";

    public FeedEntry {
        externalId = Strings.trimToNull(externalId);
        if (externalId == null) {
            throw new IllegalArgumentException("externalId is required");
        }
        if (externalId.length() > MAX_EXTERNAL_ID_LENGTH) {
            // Very long IDs are hashed so they still identify the entry without bloating the index.
            externalId = "sha256:" + Hashes.sha256Hex(externalId);
        }
        title = Strings.trimToNull(title);
        title = title == null ? UNTITLED : truncate(title, MAX_TITLE_LENGTH);
        description = Strings.trimToNull(description);
        descriptionText = Strings.trimToNull(descriptionText);
        playback = playback == null ? Playback.linkOnly() : playback;
        originalUrl = WebLinks.httpUrlOrNull(originalUrl);
        thumbnailUrl = WebLinks.httpUrlOrNull(thumbnailUrl);
        duration = duration == null || duration.isNegative() || duration.isZero() ? null : duration;
        tags = normalizeTags(tags);
    }

    /**
     * ING-03: an RSS item without a {@code <guid>} is identified by a hash of its link and publish
     * date. The title is added so entries with neither still get a stable ID. Null when the entry
     * has none of the three, because nothing would identify it on the next run.
     */
    public static String fallbackExternalId(String link, Instant publishedAt, String title) {
        String l = Strings.trimToNull(link);
        String t = Strings.trimToNull(title);
        if (l == null && publishedAt == null && t == null) {
            return null;
        }
        return "sha256:" + Hashes.sha256Hex(Objects.toString(l, "") + "\u001f"
                + Objects.toString(publishedAt, "") + "\u001f" + Objects.toString(t, ""));
    }

    /** Lowercased, trimmed, de-duplicated tags; at most {@value #MAX_TAGS}. */
    public static Set<String> normalizeTags(Collection<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String tag : raw) {
            if (out.size() == MAX_TAGS) {
                break;
            }
            String t = tag == null ? "" : tag.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && t.length() <= MAX_TAG_LENGTH) {
                out.add(t);
            }
        }
        return Collections.unmodifiableSet(out);
    }

    /**
     * ING-04 change detection: a hash of everything ingestion copies onto an item. It is taken from
     * the feed entry, not the item, so admin overrides never make an unchanged entry look changed.
     */
    public String contentHash() {
        String joined = String.join("\u001f",
                title,
                Objects.toString(description, ""),
                Objects.toString(publishedAt, ""),
                playback.fingerprint(),
                Objects.toString(originalUrl, ""),
                Objects.toString(thumbnailUrl, ""),
                duration == null ? "" : Long.toString(duration.toSeconds()),
                tags.stream().sorted().collect(Collectors.joining(",")));
        return "sha256:" + Hashes.sha256Hex(joined);
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}
