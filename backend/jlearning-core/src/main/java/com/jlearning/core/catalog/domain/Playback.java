package com.jlearning.core.catalog.domain;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * How an item is played (LRN-08): an embedded YouTube player, an HTML5 player for an audio or video
 * enclosure, or only a link to the original page. Use the factories; they enforce the rules.
 */
public record Playback(PlaybackKind kind, String youtubeVideoId, String embedUrl, String enclosureUrl,
                       String mimeType, Long lengthBytes) {

    public static final String YOUTUBE_EMBED_BASE = "https://www.youtube.com/embed/";
    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{6,32}$");

    /** Used when an enclosure has no MIME type. */
    private static final Map<String, String> MIME_BY_EXTENSION = Map.ofEntries(
            Map.entry("mp3", "audio/mpeg"), Map.entry("m4a", "audio/mp4"), Map.entry("aac", "audio/aac"),
            Map.entry("ogg", "audio/ogg"), Map.entry("oga", "audio/ogg"), Map.entry("opus", "audio/opus"),
            Map.entry("wav", "audio/wav"), Map.entry("flac", "audio/flac"),
            Map.entry("mp4", "video/mp4"), Map.entry("m4v", "video/mp4"), Map.entry("webm", "video/webm"),
            Map.entry("mov", "video/quicktime"));

    public static Playback linkOnly() {
        return new Playback(PlaybackKind.LINK_ONLY, null, null, null, null, null);
    }

    /** A YouTube video. An ID that does not look like a YouTube video ID gives link-only playback. */
    public static Playback youTube(String videoId) {
        if (videoId == null || !VIDEO_ID.matcher(videoId.trim()).matches()) {
            return linkOnly();
        }
        String id = videoId.trim();
        return new Playback(PlaybackKind.YOUTUBE_EMBED, id, YOUTUBE_EMBED_BASE + id, null, null, null);
    }

    /**
     * A media file from an RSS or Atom enclosure. Only http(s) URLs with an {@code audio/*} or
     * {@code video/*} type (given, or guessed from the file extension) are playable; anything else
     * falls back to link only (ING-03).
     */
    public static Playback enclosure(String url, String mimeType, Long lengthBytes) {
        String safeUrl = WebLinks.httpUrlOrNull(url);
        if (safeUrl == null) {
            return linkOnly();
        }
        String mime = normalizeMime(mimeType);
        if (mime == null) {
            mime = guessMime(safeUrl);
        }
        if (mime == null || !(mime.startsWith("audio/") || mime.startsWith("video/"))) {
            return linkOnly();
        }
        Long length = lengthBytes == null || lengthBytes <= 0 ? null : lengthBytes;
        return new Playback(PlaybackKind.ENCLOSURE, null, null, safeUrl, mime, length);
    }

    /** True when {@code mimeType} (or the URL's extension) names audio or video. */
    public static boolean isMedia(String url, String mimeType) {
        return enclosure(url, mimeType, null).kind() == PlaybackKind.ENCLOSURE;
    }

    public MediaType mediaType() {
        return switch (kind) {
            case YOUTUBE_EMBED -> MediaType.VIDEO;
            case ENCLOSURE -> mimeType.startsWith("audio/") ? MediaType.AUDIO : MediaType.VIDEO;
            case LINK_ONLY -> MediaType.NONE;
        };
    }

    /** Stable text used in the change-detection hash. */
    String fingerprint() {
        return kind + "|" + nullToEmpty(youtubeVideoId) + "|" + nullToEmpty(enclosureUrl) + "|"
                + nullToEmpty(mimeType) + "|" + (lengthBytes == null ? "" : lengthBytes);
    }

    private static String normalizeMime(String raw) {
        if (raw == null) {
            return null;
        }
        String mime = raw.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return mime.isEmpty() ? null : mime;
    }

    private static String guessMime(String url) {
        String path = url.split("[?#]", 2)[0];
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        if (dot < 0 || dot < slash) {
            return null;
        }
        return MIME_BY_EXTENSION.get(path.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
