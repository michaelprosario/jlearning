package com.jlearning.core.identity.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** A unique email address, stored in lowercase. */
public record EmailAddress(String value) {

    public static final int MAX_LENGTH = 254;
    // Deliberately simple: one "@", no spaces, a dot in the domain. Ownership is proven later by email.
    private static final Pattern SHAPE = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public EmailAddress {
        String problem = problemWith(value).orElse(null);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        value = normalize(value);
    }

    public static String normalize(String raw) {
        return raw == null ? null : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static Optional<String> problemWith(String raw) {
        String normalized = normalize(raw);
        if (normalized == null || normalized.isEmpty()) {
            return Optional.of("Email is required.");
        }
        if (normalized.length() > MAX_LENGTH || !SHAPE.matcher(normalized).matches()) {
            return Optional.of("Email must be a valid email address.");
        }
        return Optional.empty();
    }

    @Override
    public String toString() {
        return value;
    }
}
