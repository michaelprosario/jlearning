package com.jlearning.core.shared;

import java.util.Objects;

/** A field-level validation message. {@code field} names the command property that failed. */
public record ValidationError(String field, String message) {
    public ValidationError {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(message, "message");
    }
}
