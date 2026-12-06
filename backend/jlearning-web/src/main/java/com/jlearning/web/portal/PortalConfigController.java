package com.jlearning.web.portal;

import com.jlearning.core.learning.usecase.SearchPodcastsHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public settings the portal needs before anyone signs in, such as the brand name and the features on. */
@RestController
@RequestMapping("/api/v1/portal-config")
@Tag(name = "Portal", description = "Public portal settings")
public class PortalConfigController {

    /**
     * @param name           the brand name (env {@code PORTAL_NAME})
     * @param semanticSearch learners may search by meaning (LRN-03): {@code mode: SEMANTIC} on podcast search
     */
    public record PortalConfig(String name, boolean semanticSearch) {
    }

    private final PortalProperties portal;
    private final SearchPodcastsHandler search;

    public PortalConfigController(PortalProperties portal, SearchPodcastsHandler search) {
        this.portal = portal;
        this.search = search;
    }

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Portal settings", description = "Public. Brand name shown in the portal, and which optional features are on.")
    public PortalConfig get() {
        return new PortalConfig(portal.name(), search.semanticSearchAvailable());
    }
}
