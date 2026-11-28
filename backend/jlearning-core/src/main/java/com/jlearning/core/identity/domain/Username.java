package com.jlearning.core.identity.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** A unique login name. Stored in lowercase so uniqueness is case-insensitive. */
public record Username(String value) {

    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 32;
    private static final Pattern ALLOWED = Pattern.compile("^[a-z0-9._-]+$");

    public Username {
        String problem = problemWith(value).orElse(null);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        value = normalize(value);
    }

    public static String normalize(String raw) {
        return raw == null ? null : raw.trim().toLowerCase(Locale.ROOT);
    }

    /** Returns a readable message when {@code raw} is not a valid username. */
    public static Optional<String> problemWith(String raw) {
        String normalized = normalize(raw);
        if (normalized == null || normalized.isEmpty()) {
            return Optional.of("Username is required.");
        }
        if (normalized.length() < MIN_LENGTH || normalized.length() > MAX_LENGTH) {
            return Optional.of("Username must be between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters.");
        }
        if (!ALLOWED.matcher(normalized).matches()) {
            return Optional.of("Username may only contain letters, digits, '.', '_' and '-'.");
        }
        return Optional.empty();
    }

    @Override
    public String toString() {
        return value;
    }
}
