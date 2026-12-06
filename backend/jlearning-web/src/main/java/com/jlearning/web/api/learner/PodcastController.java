package com.jlearning.web.api.learner;

import com.jlearning.core.learning.usecase.GetPodcastDetailsHandler;
import com.jlearning.core.learning.usecase.GetPodcastDetailsQuery;
import com.jlearning.core.learning.usecase.GetRecentPodcastsHandler;
import com.jlearning.core.learning.usecase.GetRecentPodcastsQuery;
import com.jlearning.core.learning.usecase.PodcastDetails;
import com.jlearning.core.learning.usecase.PodcastListItem;
import com.jlearning.core.learning.usecase.SearchPodcastsHandler;
import com.jlearning.core.learning.usecase.SearchPodcastsQuery;
import com.jlearning.core.shared.PageResult;
import com.jlearning.web.api.ApiResult;
import com.jlearning.web.api.ResultResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** LRN-03, LRN-04, LRN-08. Requires a signed-in learner or admin. */
@RestController
@RequestMapping("/api/v1/podcasts")
@Tag(name = "Podcasts", description = "LRN-03 search, LRN-04 recent podcasts, LRN-08 podcast details")
@SecurityRequirement(name = "bearer")
public class PodcastController {

    private final SearchPodcastsHandler search;
    private final GetRecentPodcastsHandler recent;
    private final GetPodcastDetailsHandler details;

    public PodcastController(SearchPodcastsHandler search, GetRecentPodcastsHandler recent,
                             GetPodcastDetailsHandler details) {
        this.search = search;
        this.recent = recent;
        this.details = details;
    }

    @PostMapping("/search")
    @Operation(summary = "SearchPodcastsQuery",
            description = "Keyword search (mode KEYWORD, the default) over title, description, source name and tags, "
                    + "by relevance then newest; or search by meaning (mode SEMANTIC), best match first. "
                    + "SEMANTIC responds 503 when semantic search is turned off or its index isn't ready.")
    public ResponseEntity<ApiResult<PageResult<PodcastListItem>>> search(
            @AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) LearnerRequests.SearchPodcasts body) {
        LearnerRequests.SearchPodcasts q = body == null ? new LearnerRequests.SearchPodcasts(null, null, null, null, null, null) : body;
        return ResultResponses.toResponse(search.handle(new SearchPodcastsQuery(SignedInLearner.id(jwt),
                q.keyword(), q.sourceId(), q.mediaType(), q.page(), q.pageSize(), q.mode())));
    }

    @PostMapping("/recent")
    @Operation(summary = "GetRecentPodcastsQuery", description = "Newest podcasts first.")
    public ResponseEntity<ApiResult<PageResult<PodcastListItem>>> recent(
            @AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) LearnerRequests.Page body) {
        LearnerRequests.Page q = body == null ? new LearnerRequests.Page(null, null) : body;
        return ResultResponses.toResponse(
                recent.handle(new GetRecentPodcastsQuery(SignedInLearner.id(jwt), q.page(), q.pageSize())));
    }

    @PostMapping("/details")
    @Operation(summary = "GetPodcastDetailsQuery", description = "One podcast, with the player that matches its media.")
    public ResponseEntity<ApiResult<PodcastDetails>> details(
            @AuthenticationPrincipal Jwt jwt, @RequestBody LearnerRequests.PodcastId body) {
        return ResultResponses.toResponse(
                details.handle(new GetPodcastDetailsQuery(SignedInLearner.id(jwt), body.podcastId())));
    }
}
