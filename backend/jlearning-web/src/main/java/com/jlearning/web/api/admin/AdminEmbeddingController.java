package com.jlearning.web.api.admin;

import com.jlearning.core.embedding.usecase.EmbeddingStatusView;
import com.jlearning.core.embedding.usecase.GetEmbeddingStatusHandler;
import com.jlearning.core.embedding.usecase.GetEmbeddingStatusQuery;
import com.jlearning.core.embedding.usecase.PopulateEmbeddingsCommand;
import com.jlearning.core.embedding.usecase.PopulateEmbeddingsHandler;
import com.jlearning.core.embedding.usecase.PopulateEmbeddingsStarted;
import com.jlearning.core.embedding.usecase.SemanticSearchHandler;
import com.jlearning.core.embedding.usecase.SemanticSearchQuery;
import com.jlearning.core.embedding.usecase.SemanticSearchView;
import com.jlearning.web.api.ApiResult;
import com.jlearning.web.api.ResultResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADM-06: populate content item embeddings and try semantic search (docs/semanticSearch.md §7). Every
 * operation requires the {@code ADMIN} role (enforced in the security configuration).
 */
@RestController
@Tag(name = "Admin: embeddings", description = "ADM-06 populate embeddings and test semantic search")
@SecurityRequirement(name = "bearer")
public class AdminEmbeddingController {

    private final GetEmbeddingStatusHandler status;
    private final PopulateEmbeddingsHandler populate;
    private final SemanticSearchHandler search;

    public AdminEmbeddingController(GetEmbeddingStatusHandler status, PopulateEmbeddingsHandler populate,
                                    SemanticSearchHandler search) {
        this.status = status;
        this.populate = populate;
        this.search = search;
    }

    @PostMapping("/api/v1/admin/embeddings/status")
    @Operation(summary = "GetEmbeddingStatusQuery",
            description = "Model, items embedded and pending, vector index status, and whether a populate is running.")
    public ResponseEntity<ApiResult<EmbeddingStatusView>> status() {
        return ResultResponses.toResponse(status.handle(new GetEmbeddingStatusQuery()));
    }

    @PostMapping("/api/v1/admin/embeddings/populate")
    @Operation(summary = "PopulateEmbeddingsCommand",
            description = "Embed content items in the background: scope PENDING (default) embeds items waiting for an "
                    + "embedding; ALL checks every item. Responds 409 if a pass is already running and 503 if "
                    + "embeddings are turned off.")
    public ResponseEntity<ApiResult<PopulateEmbeddingsStarted>> populate(
            @RequestBody(required = false) PopulateEmbeddingsCommand command) {
        return ResultResponses.toResponse(populate.handle(command));
    }

    @PostMapping("/api/v1/admin/semantic-search/query")
    @Operation(summary = "SemanticSearchQuery",
            description = "Content items closest in meaning to the query, best first, with similarity scores. "
                    + "Responds 503 if embeddings are off or the vector index isn't ready.")
    public ResponseEntity<ApiResult<SemanticSearchView>> semanticSearch(@RequestBody SemanticSearchQuery query) {
        return ResultResponses.toResponse(search.handle(query));
    }
}
