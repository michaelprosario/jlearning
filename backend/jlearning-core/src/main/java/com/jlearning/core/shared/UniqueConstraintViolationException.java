package com.jlearning.core.shared;

/**
 * Thrown by a repository adapter when a save breaks a uniqueness rule (e.g. a race between two
 * registrations). {@code field} names the domain property, so use cases can report a field error.
 */
public class UniqueConstraintViolationException extends RuntimeException {

    private final String field;

    public UniqueConstraintViolationException(String field, Throwable cause) {
        super("Unique constraint violated on " + field, cause);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
