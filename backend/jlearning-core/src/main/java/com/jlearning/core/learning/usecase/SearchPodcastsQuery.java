package com.jlearning.core.learning.usecase;

import java.util.UUID;

/**
 * LRN-03: keyword search over title, description, source name and tags. {@code sourceId} and
 * {@code mediaType} ({@code VIDEO} or {@code AUDIO}) are optional filters. {@code userId} is the
 * signed-in learner, used for bookmark state.
 */
public record SearchPodcastsQuery(UUID userId, String keyword, UUID sourceId, String mediaType,
                                  Integer page, Integer pageSize) {
}
