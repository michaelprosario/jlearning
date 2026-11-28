package com.jlearning.infrastructure.feed;

/** A fetch that could not complete. The message is safe to show to an admin. */
public class FeedFetchException extends Exception {

    public FeedFetchException(String message) {
        super(message);
    }

    public FeedFetchException(String message, Throwable cause) {
        super(message, cause);
    }
}
