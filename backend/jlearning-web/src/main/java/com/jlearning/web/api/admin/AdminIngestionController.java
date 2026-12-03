package com.jlearning.web.api.admin;

import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import com.jlearning.core.ingestion.usecase.GetIngestionRunDetailsHandler;
import com.jlearning.core.ingestion.usecase.GetIngestionRunDetailsQuery;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsHandler;
import com.jlearning.core.ingestion.usecase.GetIngestionRunsQuery;
import com.jlearning.core.ingestion.usecase.IngestionLogEntryView;
import com.jlearning.core.ingestion.usecase.IngestionRunView;
import com.jlearning.core.ingestion.usecase.SearchIngestionLogHandler;
import com.jlearning.core.ingestion.usecase.SearchIngestionLogQuery;
import com.jlearning.core.ingestion.usecase.TriggerIngestionCommand;
import com.jlearning.core.ingestion.usecase.TriggerIngestionHandler;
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

import java.util.UUID;

/** ADM-03 and ADM-05. Every operation requires the {@code ADMIN} role (enforced in the security configuration). */
@RestController
@RequestMapping("/api/v1/admin/ingestion")
@Tag(name = "Admin: ingestion", description = "ADM-03 trigger and monitor ingestion; ADM-05 ingestion log")
@SecurityRequirement(name = "bearer")
public class AdminIngestionController {

    /** Request body for {@code /trigger}. The admin's identity comes from the access token, never the body. */
    public record TriggerIngestionRequest(UUID sourceId) {
    }

    private final TriggerIngestionHandler trigger;
    private final GetIngestionRunsHandler runs;
    private final GetIngestionRunDetailsHandler runDetails;
    private final SearchIngestionLogHandler searchLog;

    public AdminIngestionController(TriggerIngestionHandler trigger, GetIngestionRunsHandler runs,
                                    GetIngestionRunDetailsHandler runDetails, SearchIngestionLogHandler searchLog) {
        this.trigger = trigger;
        this.runs = runs;
        this.runDetails = runDetails;
        this.searchLog = searchLog;
    }

    @PostMapping("/trigger")
    @Operation(summary = "TriggerIngestionCommand",
            description = "Run ingestion now for one source, or for all active sources when sourceId is omitted. "
                    + "Returns at once with the RUNNING run; responds 409 if a run is already in progress.")
    public ResponseEntity<ApiResult<IngestionRunView>> trigger(
            @RequestBody(required = false) TriggerIngestionRequest request, @AuthenticationPrincipal Jwt jwt) {
        UUID sourceId = request == null ? null : request.sourceId();
        UUID adminId = jwt == null ? null : UUID.fromString(jwt.getSubject());
        return ResultResponses.toResponse(trigger.handle(new TriggerIngestionCommand(sourceId, adminId)));
    }

    @PostMapping("/runs")
    @Operation(summary = "GetIngestionRunsQuery", description = "Run history, newest first.")
    public ResponseEntity<ApiResult<PageResult<IngestionRunSummary>>> runs(
            @RequestBody(required = false) GetIngestionRunsQuery query) {
        return ResultResponses.toResponse(runs.handle(query));
    }

    @PostMapping("/run-details")
    @Operation(summary = "GetIngestionRunDetailsQuery", description = "Per-source counts and errors for one run.")
    public ResponseEntity<ApiResult<IngestionRunView>> runDetails(@RequestBody GetIngestionRunDetailsQuery query) {
        return ResultResponses.toResponse(runDetails.handle(query));
    }

    @PostMapping("/log")
    @Operation(summary = "SearchIngestionLogQuery",
            description = "Ingestion log, newest first: items added, updated or failed, and sources whose feed "
                    + "failed. Every filter is optional; 'from' is inclusive and 'to' exclusive.")
    public ResponseEntity<ApiResult<PageResult<IngestionLogEntryView>>> log(
            @RequestBody(required = false) SearchIngestionLogQuery query) {
        return ResultResponses.toResponse(searchLog.handle(query));
    }
}
