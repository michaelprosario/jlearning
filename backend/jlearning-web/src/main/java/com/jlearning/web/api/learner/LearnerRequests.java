package com.jlearning.web.api.learner;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/**
 * Request bodies for learner operations. They mirror the Core queries and commands without
 * {@code userId}, which the controllers take from the access token.
 */
final class LearnerRequests {

    private LearnerRequests() {
    }

    @Schema(name = "SearchPodcastsQuery")
    record SearchPodcasts(String keyword, UUID sourceId,
                          @Schema(allowableValues = {"VIDEO", "AUDIO"}) String mediaType,
                          Integer page, Integer pageSize,
                          @Schema(allowableValues = {"KEYWORD", "SEMANTIC"}, defaultValue = "KEYWORD",
                                  description = "SEMANTIC matches by meaning; only when the portal config "
                                          + "reports semanticSearch") String mode) {
    }

    @Schema(name = "PageQuery")
    record Page(Integer page, Integer pageSize) {
    }

    @Schema(name = "PodcastIdRequest")
    record PodcastId(UUID podcastId) {
    }

    @Schema(name = "SearchContentSourcesQuery")
    record SearchSources(String keyword, Integer page, Integer pageSize) {
    }

    @Schema(name = "SourceIdRequest")
    record SourceId(UUID sourceId) {
    }
}
