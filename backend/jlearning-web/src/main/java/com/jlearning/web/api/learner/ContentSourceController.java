package com.jlearning.web.api.learner;

import com.jlearning.core.learning.usecase.GetContentSourceHandler;
import com.jlearning.core.learning.usecase.GetContentSourceQuery;
import com.jlearning.core.learning.usecase.LearnerSourceView;
import com.jlearning.core.learning.usecase.SearchContentSourcesHandler;
import com.jlearning.core.learning.usecase.SearchContentSourcesQuery;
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

/**
 * Learner browsing of active content sources. A source's podcasts come from
 * {@code POST /api/v1/podcasts/search} with {@code sourceId}.
 */
@RestController
@RequestMapping("/api/v1/sources")
@Tag(name = "Content sources (learner)", description = "Explore active content sources")
@SecurityRequirement(name = "bearer")
public class ContentSourceController {

    private final SearchContentSourcesHandler search;
    private final GetContentSourceHandler details;

    public ContentSourceController(SearchContentSourcesHandler search, GetContentSourceHandler details) {
        this.search = search;
        this.details = details;
    }

    @PostMapping("/search")
    @Operation(summary = "SearchContentSourcesQuery", description = "Active content sources, ordered by name.")
    public ResponseEntity<ApiResult<PageResult<LearnerSourceView>>> search(
            @AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) LearnerRequests.SearchSources body) {
        LearnerRequests.SearchSources q = body == null ? new LearnerRequests.SearchSources(null, null, null) : body;
        return ResultResponses.toResponse(search.handle(
                new SearchContentSourcesQuery(SignedInLearner.id(jwt), q.keyword(), q.page(), q.pageSize())));
    }

    @PostMapping("/details")
    @Operation(summary = "GetContentSourceQuery", description = "One active content source.")
    public ResponseEntity<ApiResult<LearnerSourceView>> details(
            @AuthenticationPrincipal Jwt jwt, @RequestBody LearnerRequests.SourceId body) {
        return ResultResponses.toResponse(
                details.handle(new GetContentSourceQuery(SignedInLearner.id(jwt), body.sourceId())));
    }
}
