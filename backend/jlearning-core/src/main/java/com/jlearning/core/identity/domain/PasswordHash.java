package com.jlearning.core.identity.domain;

import java.util.Objects;

/** A one-way password hash produced by {@link com.jlearning.core.identity.port.PasswordHasher}. */
public record PasswordHash(String value) {

    public PasswordHash {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Password hash must not be blank");
        }
    }

    @Override
    public String toString() {
        return "PasswordHash[****]";
    }
}
