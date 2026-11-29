package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** Learner list of active content sources, ordered by name. {@code keyword} is optional. */
public record SearchContentSourcesQuery(UUID userId, String keyword, Integer page, Integer pageSize) {
}
