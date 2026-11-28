package com.jlearning.web.portal;

import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Serves a portal file when it exists, and {@code index.html} for an Angular route (a deep link such as
 * {@code /podcasts/123} opened directly or refreshed). Everything else, including a missing
 * {@code .js} file, resolves to nothing and gets a 404.
 */
class PortalResourceResolver extends PathResourceResolver {

    static final String INDEX = "index.html";

    @Override
    protected Resource getResource(String resourcePath, Resource location) throws IOException {
        if (PortalRoutes.isServerPath(resourcePath)) {
            return null;
        }
        // The parent returns a readable file (not a directory). The resource handler already rejects "..",
        // but check here too that the file stays inside the portal directory.
        Resource file = super.getResource(resourcePath, location);
        if (file != null) {
            return isInside(file, location) ? file : null;
        }
        return PortalRoutes.isClientRoute(resourcePath) ? super.getResource(INDEX, location) : null;
    }

    private boolean isInside(Resource file, Resource location) throws IOException {
        if (!location.isFile()) {
            return checkResource(file, location);
        }
        Path root = location.getFile().toPath().toAbsolutePath().normalize();
        Path target = file.getFile().toPath().toAbsolutePath().normalize();
        return target.startsWith(root);
    }
}
