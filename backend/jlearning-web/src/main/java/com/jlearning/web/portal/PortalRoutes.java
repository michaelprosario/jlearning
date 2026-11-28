package com.jlearning.web.portal;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Which request paths belong to the Angular portal when the API serves it (single-container deployment).
 * Paths here have no leading slash, as Spring's resource resolvers see them.
 */
public final class PortalRoutes {

    /** Server-side paths. They never fall back to {@code index.html} and are never public portal files. */
    private static final List<String> SERVER_PREFIXES = List.of("api", "actuator", "v3/api-docs", "swagger-ui", "error");

    /**
     * Files the production build names with a content hash ({@code outputHashing: all}), such as
     * {@code main-MQ7DXHLF.js} or {@code chunk--_OZ0FcF.js}, plus everything under {@code media/}.
     */
    private static final Pattern HASHED_FILE = Pattern.compile("(?:[^/]+-[A-Za-z0-9_-]{8}\\.(?:js|css|map)|media/.+)");

    private PortalRoutes() {
    }

    /** True when the path is handled by the server, not the portal. */
    public static boolean isServerPath(String path) {
        String p = stripLeadingSlash(path);
        return SERVER_PREFIXES.stream().anyMatch(prefix -> p.equals(prefix) || p.startsWith(prefix + "/"));
    }

    /**
     * True for an Angular route such as {@code podcasts/123} or {@code admin/ingestion}: a portal path
     * whose last segment has no file extension. A missing file such as {@code chunk-gone.js} is not a
     * route, so it gets a 404 instead of {@code index.html}.
     */
    public static boolean isClientRoute(String path) {
        String p = stripLeadingSlash(path);
        if (isServerPath(p)) {
            return false;
        }
        String lastSegment = p.substring(p.lastIndexOf('/') + 1);
        return !lastSegment.contains(".");
    }

    /** True when the file can be cached forever, because a new build gives it a new name. */
    public static boolean isHashedFile(String path) {
        return HASHED_FILE.matcher(stripLeadingSlash(path)).matches();
    }

    /** A GET or HEAD for a portal file or route. These are public: they hold no data, and the API enforces access. */
    public static boolean isPortalRequest(HttpServletRequest request) {
        String method = request.getMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            return false;
        }
        return !isServerPath(pathWithinApplication(request));
    }

    static String pathWithinApplication(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private static String stripLeadingSlash(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }
}
