package com.jlearning.web.api.admin;

import com.jlearning.core.catalog.usecase.AddContentSourceCommand;
import com.jlearning.core.catalog.usecase.AddContentSourceHandler;
import com.jlearning.core.catalog.usecase.ContentSourceView;
import com.jlearning.core.catalog.usecase.DeactivateContentSourceCommand;
import com.jlearning.core.catalog.usecase.DeactivateContentSourceHandler;
import com.jlearning.core.catalog.usecase.GetContentSourceAdminHandler;
import com.jlearning.core.catalog.usecase.GetContentSourceAdminQuery;
import com.jlearning.core.catalog.usecase.OpmlImportPreview;
import com.jlearning.core.catalog.usecase.PreviewOpmlImportCommand;
import com.jlearning.core.catalog.usecase.PreviewOpmlImportHandler;
import com.jlearning.core.catalog.usecase.ReactivateContentSourceCommand;
import com.jlearning.core.catalog.usecase.ReactivateContentSourceHandler;
import com.jlearning.core.catalog.usecase.SearchContentSourcesAdminHandler;
import com.jlearning.core.catalog.usecase.SearchContentSourcesAdminQuery;
import com.jlearning.core.catalog.usecase.SetSourceIngestionEnabledCommand;
import com.jlearning.core.catalog.usecase.SetSourceIngestionEnabledHandler;
import com.jlearning.core.catalog.usecase.UpdateContentSourceCommand;
import com.jlearning.core.catalog.usecase.UpdateContentSourceHandler;
import com.jlearning.core.catalog.usecase.ValidateContentSourceFeedCommand;
import com.jlearning.core.catalog.usecase.ValidateContentSourceFeedHandler;
import com.jlearning.core.catalog.usecase.ValidatedFeed;
import com.jlearning.core.shared.PageResult;
import com.jlearning.web.api.ApiResult;
import com.jlearning.web.api.ResultResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ADM-01 and ADM-04 (OPML import). Every operation requires the {@code ADMIN} role (enforced in the security configuration). */
@RestController
@RequestMapping("/api/v1/admin/content-sources")
@Tag(name = "Admin: content sources", description = "ADM-01 manage YouTube, RSS and Atom content sources; ADM-04 import them from OPML")
@SecurityRequirement(name = "bearer")
public class AdminContentSourceController {

    private final SearchContentSourcesAdminHandler search;
    private final GetContentSourceAdminHandler get;
    private final ValidateContentSourceFeedHandler validateFeed;
    private final AddContentSourceHandler add;
    private final UpdateContentSourceHandler update;
    private final DeactivateContentSourceHandler deactivate;
    private final ReactivateContentSourceHandler reactivate;
    private final SetSourceIngestionEnabledHandler setIngestionEnabled;
    private final PreviewOpmlImportHandler previewOpml;

    public AdminContentSourceController(SearchContentSourcesAdminHandler search, GetContentSourceAdminHandler get,
                                        ValidateContentSourceFeedHandler validateFeed, AddContentSourceHandler add,
                                        UpdateContentSourceHandler update, DeactivateContentSourceHandler deactivate,
                                        ReactivateContentSourceHandler reactivate,
                                        SetSourceIngestionEnabledHandler setIngestionEnabled,
                                        PreviewOpmlImportHandler previewOpml) {
        this.search = search;
        this.get = get;
        this.validateFeed = validateFeed;
        this.add = add;
        this.update = update;
        this.deactivate = deactivate;
        this.reactivate = reactivate;
        this.setIngestionEnabled = setIngestionEnabled;
        this.previewOpml = previewOpml;
    }

    @PostMapping("/search")
    @Operation(summary = "SearchContentSourcesAdminQuery", description = "List and search all sources, including inactive ones.")
    public ResponseEntity<ApiResult<PageResult<ContentSourceView>>> search(
            @RequestBody(required = false) SearchContentSourcesAdminQuery query) {
        return ResultResponses.toResponse(search.handle(query));
    }

    @PostMapping("/get")
    @Operation(summary = "GetContentSourceAdminQuery")
    public ResponseEntity<ApiResult<ContentSourceView>> get(@RequestBody GetContentSourceAdminQuery query) {
        return ResultResponses.toResponse(get.handle(query));
    }

    @PostMapping("/validate-feed")
    @Operation(summary = "ValidateContentSourceFeedCommand",
            description = "Fetch the feed once, check it matches its type, and preview its 5 newest entries.")
    public ResponseEntity<ApiResult<ValidatedFeed>> validateFeed(@RequestBody ValidateContentSourceFeedCommand command) {
        return ResultResponses.toResponse(validateFeed.handle(command));
    }

    @PostMapping("/add")
    @Operation(summary = "AddContentSourceCommand")
    public ResponseEntity<ApiResult<ContentSourceView>> add(@RequestBody AddContentSourceCommand command) {
        return ResultResponses.toResponse(add.handle(command));
    }

    @PostMapping("/update")
    @Operation(summary = "UpdateContentSourceCommand", description = "Changing the feed locator or type re-runs validation.")
    public ResponseEntity<ApiResult<ContentSourceView>> update(@RequestBody UpdateContentSourceCommand command) {
        return ResultResponses.toResponse(update.handle(command));
    }

    @PostMapping("/deactivate")
    @Operation(summary = "DeactivateContentSourceCommand")
    public ResponseEntity<ApiResult<ContentSourceView>> deactivate(@RequestBody DeactivateContentSourceCommand command) {
        return ResultResponses.toResponse(deactivate.handle(command));
    }

    @PostMapping("/reactivate")
    @Operation(summary = "ReactivateContentSourceCommand")
    public ResponseEntity<ApiResult<ContentSourceView>> reactivate(@RequestBody ReactivateContentSourceCommand command) {
        return ResultResponses.toResponse(reactivate.handle(command));
    }

    @PostMapping("/set-ingestion-enabled")
    @Operation(summary = "SetSourceIngestionEnabledCommand")
    public ResponseEntity<ApiResult<ContentSourceView>> setIngestionEnabled(
            @RequestBody SetSourceIngestionEnabledCommand command) {
        return ResultResponses.toResponse(setIngestionEnabled.handle(command));
    }

    @PostMapping("/preview-opml")
    @Operation(summary = "PreviewOpmlImportCommand",
            description = "ADM-04: parse pasted OPML and classify each feed against the registered sources. "
                    + "Nothing is fetched or saved; import the chosen rows with /add.")
    public ResponseEntity<ApiResult<OpmlImportPreview>> previewOpml(@RequestBody PreviewOpmlImportCommand command) {
        return ResultResponses.toResponse(previewOpml.handle(command));
    }
}
