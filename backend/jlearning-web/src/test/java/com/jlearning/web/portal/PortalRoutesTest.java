package com.jlearning.web.portal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class PortalRoutesTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "/", "search", "/bookmarks", "podcasts/0f8c2a5e-1d2b-4c3d-9e8f-123456789abc",
            "admin/content-sources/42/edit", "admin/ingestion/runs/7", "apiary", "errors/page"})
    void angularRoutesFallBackToIndex(String path) {
        assertThat(PortalRoutes.isClientRoute(path)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"api", "api/v1/podcasts/recent", "/api/unknown", "actuator/health", "v3/api-docs",
            "swagger-ui/index.html", "error"})
    void serverPathsNeverFallBackToIndex(String path) {
        assertThat(PortalRoutes.isServerPath(path)).isTrue();
        assertThat(PortalRoutes.isClientRoute(path)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"chunk-gone.js", "main-MQ7DXHLF.js", "favicon.ico", "media/logo.svg"})
    void filesAreNotRoutes(String path) {
        assertThat(PortalRoutes.isClientRoute(path)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"main-MQ7DXHLF.js", "chunk--_OZ0FcF.js", "chunk-27LZC3Vh.js", "styles-EWC6GRNC.css",
            "/polyfills-ABCDEFGH.js", "media/logo-1234.svg"})
    void hashedBuildFilesAreImmutable(String path) {
        assertThat(PortalRoutes.isHashedFile(path)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"index.html", "", "favicon.ico", "podcasts/abc-12345678", "main.js", "chunk-short.js"})
    void otherPathsAreRevalidated(String path) {
        assertThat(PortalRoutes.isHashedFile(path)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD"})
    void portalReadsArePortalRequests(String method) {
        assertThat(PortalRoutes.isPortalRequest(new MockHttpServletRequest(method, "/podcasts/1"))).isTrue();
        assertThat(PortalRoutes.isPortalRequest(new MockHttpServletRequest(method, "/main-MQ7DXHLF.js"))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/podcasts/recent", "/api/unknown", "/actuator/env", "/error"})
    void serverPathsAreNotPortalRequests(String uri) {
        assertThat(PortalRoutes.isPortalRequest(new MockHttpServletRequest("GET", uri))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE", "PATCH"})
    void writesAreNeverPortalRequests(String method) {
        assertThat(PortalRoutes.isPortalRequest(new MockHttpServletRequest(method, "/podcasts/1"))).isFalse();
    }
}
