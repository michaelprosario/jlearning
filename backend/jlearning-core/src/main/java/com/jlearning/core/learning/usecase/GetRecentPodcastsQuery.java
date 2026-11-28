package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-04: newest podcasts first. The subscribed-only toggle (P1) arrives with subscriptions. */
public record GetRecentPodcastsQuery(UUID userId, Integer page, Integer pageSize) {
}
