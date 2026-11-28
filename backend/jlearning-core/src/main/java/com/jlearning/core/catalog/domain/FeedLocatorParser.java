package com.jlearning.core.catalog.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Pure parsing of the feed locators an admin can enter (ADM-01). It never touches the network:
 * a channel URL that needs a lookup (e.g. {@code /@handle}) is reported as {@link NeedsChannelLookup}.
 */
public final class FeedLocatorParser {

    public static final String YOUTUBE_FEED_BASE = "https://www.youtube.com/feeds/videos.xml";

    private static final Pattern CHANNEL_ID = Pattern.compile("^UC[A-Za-z0-9_-]{22}$");
    private static final Pattern PLAYLIST_ID = Pattern.compile("^[A-Za-z0-9_-]{10,64}$");
    private static final Pattern KNOWN_PLAYLIST_PREFIX = Pattern.compile("^(PL|UU|LL|FL|OL|RD|UL|PU)[A-Za-z0-9_-]{10,62}$");

    /** Outcome of parsing one locator. */
    public sealed interface Parse permits Parsed, NeedsChannelLookup, Invalid {
    }

    /** A usable locator: {@code value} is stored and must be unique, {@code feedUrl} is fetched. */
    public record Parsed(SourceType type, String value, String feedUrl) implements Parse {
        public FeedLocator toFeedLocator() {
            return new FeedLocator(value, feedUrl);
        }
    }

    /** A YouTube channel URL whose channel ID must be looked up (handle, custom or user URL). */
    public record NeedsChannelLookup(String url) implements Parse {
    }

    public record Invalid(String message) implements Parse {
    }

    public static Parsed youTubeChannel(String channelId) {
        return new Parsed(SourceType.YOUTUBE_CHANNEL, channelId, YOUTUBE_FEED_BASE + "?channel_id=" + channelId);
    }

    public static Parsed youTubePlaylist(String playlistId) {
        return new Parsed(SourceType.YOUTUBE_PLAYLIST, playlistId, YOUTUBE_FEED_BASE + "?playlist_id=" + playlistId);
    }

    public static boolean isChannelId(String value) {
        return value != null && CHANNEL_ID.matcher(value).matches();
    }

    /** Parses {@code raw} as the given type. */
    public Parse parse(SourceType type, String raw) {
        String locator = raw == null ? "" : raw.trim();
        if (locator.isEmpty()) {
            return new Invalid("Feed locator is required.");
        }
        return switch (type) {
            case YOUTUBE_CHANNEL -> parseChannel(locator);
            case YOUTUBE_PLAYLIST -> parsePlaylist(locator);
            case RSS, ATOM -> parseFeedUrl(locator)
                    .<Parse>map(url -> new Parsed(type, url, url))
                    .orElseGet(() -> new Invalid("Enter an absolute http(s) URL to the feed."));
        };
    }

    /**
     * Recognizes YouTube locators for automatic type detection: a channel ID, a playlist ID with a
     * known prefix, or any youtube.com URL. Empty for everything else (such as a plain feed URL).
     */
    public Optional<SourceType> detectYouTubeType(String raw) {
        String locator = raw == null ? "" : raw.trim();
        if (CHANNEL_ID.matcher(locator).matches()) {
            return Optional.of(SourceType.YOUTUBE_CHANNEL);
        }
        if (KNOWN_PLAYLIST_PREFIX.matcher(locator).matches()) {
            return Optional.of(SourceType.YOUTUBE_PLAYLIST);
        }
        Optional<URI> uri = parseHttpUri(locator);
        if (uri.isEmpty() || !isYouTubeHost(uri.get().getHost())) {
            return Optional.empty();
        }
        String path = uri.get().getPath() == null ? "" : uri.get().getPath();
        boolean isPlaylist = queryParam(uri.get(), "list").isPresent()
                || queryParam(uri.get(), "playlist_id").isPresent();
        // A watch URL inside a playlist (watch?v=...&list=...) is treated as the playlist.
        return Optional.of(isPlaylist || path.startsWith("/playlist")
                ? SourceType.YOUTUBE_PLAYLIST
                : SourceType.YOUTUBE_CHANNEL);
    }

    /** Validates and normalizes an absolute http(s) URL: lowercase scheme and host, no fragment. */
    public Optional<String> parseFeedUrl(String raw) {
        return parseHttpUri(raw).map(uri -> {
            StringBuilder out = new StringBuilder()
                    .append(uri.getScheme().toLowerCase(Locale.ROOT))
                    .append("://")
                    .append(uri.getHost().toLowerCase(Locale.ROOT));
            if (uri.getPort() != -1) {
                out.append(':').append(uri.getPort());
            }
            String path = uri.getRawPath();
            out.append(path == null || path.isEmpty() ? "/" : path);
            if (uri.getRawQuery() != null) {
                out.append('?').append(uri.getRawQuery());
            }
            return out.toString();
        });
    }

    private Parse parseChannel(String locator) {
        if (CHANNEL_ID.matcher(locator).matches()) {
            return youTubeChannel(locator);
        }
        Optional<URI> uri = parseHttpUri(locator);
        if (uri.isEmpty() || !isYouTubeHost(uri.get().getHost())) {
            return new Invalid("Enter a YouTube channel ID (starting with UC) or a YouTube channel URL.");
        }
        Optional<String> fromQuery = queryParam(uri.get(), "channel_id").filter(FeedLocatorParser::isChannelId);
        if (fromQuery.isPresent()) {
            return youTubeChannel(fromQuery.get());
        }
        String[] segments = segments(uri.get());
        if (segments.length >= 2 && segments[0].equals("channel")) {
            return isChannelId(segments[1])
                    ? youTubeChannel(segments[1])
                    : new Invalid("The channel ID in this URL is not valid.");
        }
        if (segments.length >= 1 && (segments[0].startsWith("@") || segments[0].equals("c") || segments[0].equals("user"))) {
            return new NeedsChannelLookup(parseFeedUrl(locator).orElse(locator));
        }
        return new Invalid("This YouTube URL is not a channel URL.");
    }

    private Parse parsePlaylist(String locator) {
        if (PLAYLIST_ID.matcher(locator).matches()) {
            return youTubePlaylist(locator);
        }
        Optional<URI> uri = parseHttpUri(locator);
        if (uri.isEmpty() || !isYouTubeHost(uri.get().getHost())) {
            return new Invalid("Enter a YouTube playlist ID or a YouTube playlist URL.");
        }
        Optional<String> id = queryParam(uri.get(), "list").or(() -> queryParam(uri.get(), "playlist_id"));
        return id.filter(v -> PLAYLIST_ID.matcher(v).matches())
                .<Parse>map(FeedLocatorParser::youTubePlaylist)
                .orElseGet(() -> new Invalid("This YouTube URL does not contain a playlist ID."));
    }

    private static Optional<URI> parseHttpUri(String raw) {
        if (raw == null || raw.isBlank() || raw.chars().anyMatch(Character::isWhitespace)) {
            return Optional.empty();
        }
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                return Optional.empty();
            }
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getRawUserInfo() != null) {
                return Optional.empty();
            }
            return Optional.of(uri);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    private static boolean isYouTubeHost(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("youtube.com") || h.endsWith(".youtube.com") || h.equals("youtu.be");
    }

    private static String[] segments(URI uri) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        return path.replaceAll("^/+", "").split("/+");
    }

    private static Optional<String> queryParam(URI uri, String name) {
        String query = uri.getRawQuery();
        if (query == null) {
            return Optional.empty();
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            if (key.equals(name) && eq >= 0) {
                String value = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8).trim();
                return value.isEmpty() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
