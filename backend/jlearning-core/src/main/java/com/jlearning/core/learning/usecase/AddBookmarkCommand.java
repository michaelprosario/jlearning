package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-06. Idempotent. */
public record AddBookmarkCommand(UUID userId, UUID podcastId) {
}
