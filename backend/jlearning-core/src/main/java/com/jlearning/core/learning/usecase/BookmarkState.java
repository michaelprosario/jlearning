package com.jlearning.core.learning.usecase;

import java.util.UUID;

/** LRN-06: the bookmark state after a toggle, so the UI can show which state it is in. */
public record BookmarkState(UUID podcastId, boolean bookmarked) {
}
