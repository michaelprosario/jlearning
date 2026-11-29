package com.jlearning.web.portal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Serving the built Angular portal from the API (single-container deployment). Off by default, so
 * local development keeps using {@code ng serve} with its proxy.
 *
 * @param enabled  serve the portal and fall back to {@code index.html} for its routes
 * @param name     the brand name shown in the portal (env {@code PORTAL_NAME}); defaults to {@code jLearning}
 * @param location where the portal's build output is, as a Spring resource location ending in {@code /}
 */
@ConfigurationProperties(prefix = "jlearning.portal")
public record PortalProperties(boolean enabled, String name, String location) {

    public static final String DEFAULT_NAME = "jLearning";

    public PortalProperties {
        name = name == null || name.isBlank() ? DEFAULT_NAME : name.strip();
        location = location == null || location.isBlank() ? "file:/app/static/" : location;
        if (!location.endsWith("/")) {
            location = location + "/";
        }
    }
}
