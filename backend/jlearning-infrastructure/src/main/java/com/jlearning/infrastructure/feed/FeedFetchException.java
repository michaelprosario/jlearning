package com.jlearning.infrastructure.feed;

/**
 * A fetch that could not complete. The message is safe to show to an admin. {@code retryable} is
 * true for network trouble that may clear up (timeouts, resets), false for permanent problems
 * (blocked address, bad URL, oversized response).
 */
public class FeedFetchException extends Exception {

    private final boolean retryable;

    public FeedFetchException(String message) {
        this(message, null, false);
    }

    public FeedFetchException(String message, Throwable cause) {
        this(message, cause, false);
    }

    public FeedFetchException(String message, Throwable cause, boolean retryable) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
