package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** One content source as a learner sees it. Its podcasts come from {@link SearchPodcastsQuery} with {@code sourceId}. */
public record GetContentSourceQuery(UUID userId, UUID sourceId) {
}
