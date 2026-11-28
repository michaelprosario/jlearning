package com.jlearning.web.portal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PortalResourceResolverTest {

    @TempDir
    Path portalDir;

    private Resource location;
    private final PortalResourceResolver resolver = new PortalResourceResolver();

    @BeforeEach
    void buildOutput() throws IOException {
        Files.writeString(portalDir.resolve("index.html"), "<app-root></app-root>");
        Files.writeString(portalDir.resolve("main-MQ7DXHLF.js"), "console.log('main')");
        Files.createDirectories(portalDir.resolve("media"));
        Files.writeString(portalDir.resolve("media/logo.svg"), "<svg/>");
        location = new FileSystemResource(portalDir.toString() + "/");
    }

    private String filenameOf(String path) throws IOException {
        Resource resource = resolver.getResource(path, location);
        return resource == null ? null : resource.getFilename();
    }

    @Test
    void servesFilesThatExist() throws IOException {
        assertThat(filenameOf("main-MQ7DXHLF.js")).isEqualTo("main-MQ7DXHLF.js");
        assertThat(filenameOf("media/logo.svg")).isEqualTo("logo.svg");
        assertThat(filenameOf("index.html")).isEqualTo("index.html");
    }

    @Test
    void servesIndexForTheRootAndAngularRoutes() throws IOException {
        assertThat(filenameOf("")).isEqualTo("index.html");
        assertThat(filenameOf("media")).isEqualTo("index.html");
        assertThat(filenameOf("podcasts/0f8c2a5e-1d2b-4c3d-9e8f-123456789abc")).isEqualTo("index.html");
        assertThat(filenameOf("admin/content-sources/42/edit")).isEqualTo("index.html");
    }

    @Test
    void missingFilesAreNotFoundRatherThanIndex() throws IOException {
        assertThat(filenameOf("chunk-gone.js")).isNull();
        assertThat(filenameOf("media/missing.png")).isNull();
    }

    @Test
    void serverPathsAreNeverServedFromThePortal() throws IOException {
        assertThat(filenameOf("api/unknown")).isNull();
        assertThat(filenameOf("actuator/env")).isNull();
    }

    @Test
    void pathsCannotEscapeThePortalDirectory() throws IOException {
        Files.writeString(portalDir.getParent().resolve("secret.txt"), "secret");

        assertThat(filenameOf("../secret.txt")).isNull();
    }
}
