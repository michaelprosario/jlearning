package com.jlearning.web.portal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public settings the portal needs before anyone signs in, such as the brand name. */
@RestController
@RequestMapping("/api/v1/portal-config")
@Tag(name = "Portal", description = "Public portal settings")
public class PortalConfigController {

    /** @param name the brand name (env {@code PORTAL_NAME}) */
    public record PortalConfig(String name) {
    }

    private final PortalProperties portal;

    public PortalConfigController(PortalProperties portal) {
        this.portal = portal;
    }

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Portal settings", description = "Public. Brand name shown in the portal.")
    public PortalConfig get() {
        return new PortalConfig(portal.name());
    }
}
