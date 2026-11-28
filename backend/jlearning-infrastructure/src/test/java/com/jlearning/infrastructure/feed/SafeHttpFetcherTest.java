package com.jlearning.infrastructure.feed;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SafeHttpFetcherTest {

    private SafeHttpFetcher fetcherResolvingTo(String ip, boolean allowPrivate) {
        FeedFetchProperties props = new FeedFetchProperties(null, null, null, null, null, allowPrivate);
        return new SafeHttpFetcher(props, HttpClient.newHttpClient(),
                host -> new InetAddress[]{InetAddress.getByName(ip)});
    }

    @Test
    void refusesHostsThatResolveToPrivateAddresses() {
        assertThatThrownBy(() -> fetcherResolvingTo("169.254.169.254", false)
                .checkDestination(URI.create("http://metadata.example.com/latest")))
                .isInstanceOf(FeedFetchException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void allowsPublicHosts() {
        assertThatCode(() -> fetcherResolvingTo("93.184.216.34", false)
                .checkDestination(URI.create("https://example.com/feed"))).doesNotThrowAnyException();
    }

    @Test
    void privateNetworksCanBeAllowedForLocalDevelopment() {
        assertThatCode(() -> fetcherResolvingTo("127.0.0.1", true)
                .checkDestination(URI.create("http://localhost:8081/feed"))).doesNotThrowAnyException();
    }

    @Test
    void rejectsNonHttpSchemesAndCredentials() {
        SafeHttpFetcher fetcher = fetcherResolvingTo("93.184.216.34", false);
        assertThatThrownBy(() -> fetcher.get("file:///etc/passwd", null))
                .isInstanceOf(FeedFetchException.class).hasMessageContaining("http");
        assertThatThrownBy(() -> fetcher.get("https://user:pw@example.com/feed", null))
                .isInstanceOf(FeedFetchException.class).hasMessageContaining("credentials");
    }
}
