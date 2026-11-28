package com.jlearning.core.catalog.domain;

import java.util.Locale;
import java.util.Optional;

public enum SourceStatus {
    ACTIVE,
    INACTIVE;

    public static Optional<SourceStatus> parse(String raw) {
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
