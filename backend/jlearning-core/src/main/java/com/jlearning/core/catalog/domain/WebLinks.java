package com.jlearning.core.catalog.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Links copied from feeds are shown to learners, so only absolute http(s) URLs are kept. Anything
 * else ({@code javascript:}, {@code data:}, relative paths, credentials) is dropped.
 */
public final class WebLinks {

    public static final int MAX_URL_LENGTH = 2048;

    private WebLinks() {
    }

    /** The trimmed URL when it is an absolute http(s) URL with a host; otherwise null. */
    public static String httpUrlOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String url = raw.trim();
        if (url.isEmpty() || url.length() > MAX_URL_LENGTH || url.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                return null;
            }
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getRawUserInfo() != null) {
                return null;
            }
            return url;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
