package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-06. Idempotent. */
public record RemoveBookmarkCommand(UUID userId, UUID podcastId) {
}
