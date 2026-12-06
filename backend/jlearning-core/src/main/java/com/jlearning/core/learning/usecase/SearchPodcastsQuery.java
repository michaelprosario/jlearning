package com.jlearning.core.learning.usecase;

import java.util.UUID;

/**
 * LRN-03: search over learner-visible podcasts. {@code sourceId} and {@code mediaType} ({@code VIDEO} or
 * {@code AUDIO}) are optional filters. {@code mode} is {@code KEYWORD} (the default when null) or
 * {@code SEMANTIC}, which matches by meaning and needs a keyword. {@code userId} is the signed-in learner,
 * used for bookmark state.
 */
public record SearchPodcastsQuery(UUID userId, String keyword, UUID sourceId, String mediaType,
                                  Integer page, Integer pageSize, String mode) {

    /** A keyword search. */
    public SearchPodcastsQuery(UUID userId, String keyword, UUID sourceId, String mediaType,
                               Integer page, Integer pageSize) {
        this(userId, keyword, sourceId, mediaType, page, pageSize, null);
    }
}
