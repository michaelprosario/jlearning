package com.jlearning.core.identity.domain;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Password rules from LRN-01: at least 12 characters. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    /** BCrypt only uses the first 72 bytes, so longer passwords are rejected rather than truncated. */
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static Optional<String> problemWith(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            return Optional.of("Password is required.");
        }
        if (rawPassword.codePointCount(0, rawPassword.length()) < MIN_LENGTH) {
            return Optional.of("Password must be at least " + MIN_LENGTH + " characters.");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of("Password is too long (maximum " + MAX_BYTES + " bytes).");
        }
        if (rawPassword.isBlank()) {
            return Optional.of("Password must not be only spaces.");
        }
        return Optional.empty();
    }
}
