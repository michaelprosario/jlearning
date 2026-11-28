package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-07: most recently bookmarked first. */
public record GetMyBookmarksQuery(UUID userId, Integer page, Integer pageSize) {
}
