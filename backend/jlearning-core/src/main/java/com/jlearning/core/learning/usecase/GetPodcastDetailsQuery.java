package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-08. */
public record GetPodcastDetailsQuery(UUID userId, UUID podcastId) {
}
