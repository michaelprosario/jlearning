package com.jlearning.core.catalog.domain;

import java.util.Locale;
import java.util.Optional;

public enum SourceType {
    YOUTUBE_CHANNEL,
    YOUTUBE_PLAYLIST,
    RSS,
    ATOM;

    public boolean isYouTube() {
        return this == YOUTUBE_CHANNEL || this == YOUTUBE_PLAYLIST;
    }

    /** Parses a type name case-insensitively; empty when blank or unknown. */
    public static Optional<SourceType> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
