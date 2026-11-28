package com.jlearning.core.shared.port;

/** Port that runs work off the caller's thread, so a request can return before a long job ends. */
@FunctionalInterface
public interface BackgroundTasks {

    /** @throws RuntimeException if the task can't be accepted */
    void submit(Runnable task);
}
