package com.jlearning.web.api.learner;

import com.jlearning.core.learning.usecase.AddBookmarkCommand;
import com.jlearning.core.learning.usecase.AddBookmarkHandler;
import com.jlearning.core.learning.usecase.BookmarkState;
import com.jlearning.core.learning.usecase.GetMyBookmarksHandler;
import com.jlearning.core.learning.usecase.GetMyBookmarksQuery;
import com.jlearning.core.learning.usecase.PodcastListItem;
import com.jlearning.core.learning.usecase.RemoveBookmarkCommand;
import com.jlearning.core.learning.usecase.RemoveBookmarkHandler;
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

/** LRN-06, LRN-07. Bookmarks belong to the signed-in user. */
@RestController
@RequestMapping("/api/v1/bookmarks")
@Tag(name = "Bookmarks", description = "LRN-06 bookmark a podcast, LRN-07 view my bookmarks")
@SecurityRequirement(name = "bearer")
public class BookmarkController {

    private final AddBookmarkHandler add;
    private final RemoveBookmarkHandler remove;
    private final GetMyBookmarksHandler mine;

    public BookmarkController(AddBookmarkHandler add, RemoveBookmarkHandler remove, GetMyBookmarksHandler mine) {
        this.add = add;
        this.remove = remove;
        this.mine = mine;
    }

    @PostMapping("/add")
    @Operation(summary = "AddBookmarkCommand", description = "Idempotent.")
    public ResponseEntity<ApiResult<BookmarkState>> add(
            @AuthenticationPrincipal Jwt jwt, @RequestBody LearnerRequests.PodcastId body) {
        return ResultResponses.toResponse(add.handle(new AddBookmarkCommand(SignedInLearner.id(jwt), body.podcastId())));
    }

    @PostMapping("/remove")
    @Operation(summary = "RemoveBookmarkCommand", description = "Idempotent.")
    public ResponseEntity<ApiResult<BookmarkState>> remove(
            @AuthenticationPrincipal Jwt jwt, @RequestBody LearnerRequests.PodcastId body) {
        return ResultResponses.toResponse(
                remove.handle(new RemoveBookmarkCommand(SignedInLearner.id(jwt), body.podcastId())));
    }

    @PostMapping("/mine")
    @Operation(summary = "GetMyBookmarksQuery", description = "Most recently bookmarked first.")
    public ResponseEntity<ApiResult<PageResult<PodcastListItem>>> mine(
            @AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) LearnerRequests.Page body) {
        LearnerRequests.Page q = body == null ? new LearnerRequests.Page(null, null) : body;
        return ResultResponses.toResponse(
                mine.handle(new GetMyBookmarksQuery(SignedInLearner.id(jwt), q.page(), q.pageSize())));
    }
}
