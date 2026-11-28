package com.jlearning.web.portal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Cache headers for portal responses. Hashed build files are cached for a year, because a new build
 * renames them. Everything else, including {@code index.html} served for an Angular route, is
 * revalidated every time, so a deploy is picked up on the next page load.
 * <p>
 * Set before the request is handled. Spring Security's own no-store header steps aside when one is present.
 */
class PortalCacheControlFilter extends OncePerRequestFilter {

    static final String IMMUTABLE = "public, max-age=31536000, immutable";
    static final String REVALIDATE = "no-cache";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !PortalRoutes.isPortalRequest(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = PortalRoutes.pathWithinApplication(request);
        response.setHeader(HttpHeaders.CACHE_CONTROL, PortalRoutes.isHashedFile(path) ? IMMUTABLE : REVALIDATE);
        chain.doFilter(request, response);
    }
}
