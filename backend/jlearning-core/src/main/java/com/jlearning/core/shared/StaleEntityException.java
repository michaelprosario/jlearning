package com.jlearning.core.shared;

/** Thrown by a repository adapter when an entity was changed by someone else since it was loaded. */
public class StaleEntityException extends RuntimeException {

    public StaleEntityException(String message, Throwable cause) {
        super(message, cause);
    }
}
