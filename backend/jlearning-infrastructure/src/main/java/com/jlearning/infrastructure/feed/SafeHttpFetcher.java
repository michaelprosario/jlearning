package com.jlearning.infrastructure.feed;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * HTTP GET hardened against server-side request forgery (ING-03): only http(s), every hop's host
 * must resolve to public addresses, redirects are followed manually up to a limit, and the body is
 * capped. Note: the JDK client resolves DNS again when connecting, so a DNS-rebinding attacker could
 * still race the check; an egress proxy or network policy is the stronger control in production.
 */
@Component
@EnableConfigurationProperties(FeedFetchProperties.class)
public class SafeHttpFetcher {

    /** A completed response. {@code body} is capped at the configured maximum. */
    public record FetchResponse(int statusCode, String contentType, byte[] body, URI finalUri,
                                Map<String, java.util.List<String>> headers) {

        public Optional<String> header(String name) {
            return headers.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(name) && !e.getValue().isEmpty())
                    .map(e -> e.getValue().get(0))
                    .findFirst();
        }
    }

    private final FeedFetchProperties properties;
    private final HttpClient client;
    private final HostResolver resolver;

    /** Seam for tests: resolves a host name to its addresses. */
    @FunctionalInterface
    interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SafeHttpFetcher(FeedFetchProperties properties) {
        this(properties, HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build(), InetAddress::getAllByName);
    }

    SafeHttpFetcher(FeedFetchProperties properties, HttpClient client, HostResolver resolver) {
        this.properties = properties;
        this.client = client;
        this.resolver = resolver;
    }

    public FetchResponse get(String url, Map<String, String> extraHeaders) throws FeedFetchException {
        URI uri = parse(url);
        for (int hop = 0; hop <= properties.maxRedirects(); hop++) {
            checkDestination(uri);
            HttpResponse<InputStream> response = send(uri, extraHeaders);
            int status = response.statusCode();
            if (status >= 300 && status < 400 && status != 304) {
                String location = response.headers().firstValue("Location")
                        .orElseThrow(() -> new FeedFetchException("Redirect without a Location header"));
                closeQuietly(response.body());
                uri = parse(uri.resolve(location.trim()).toString());
                continue;
            }
            byte[] body = readCapped(response.body());
            return new FetchResponse(status, response.headers().firstValue("Content-Type").orElse(null),
                    body, uri, response.headers().map());
        }
        throw new FeedFetchException("Too many redirects (more than " + properties.maxRedirects() + ")");
    }

    /** Rejects anything that is not an absolute http(s) URL to a public host. */
    void checkDestination(URI uri) throws FeedFetchException {
        String host = uri.getHost();
        if (host == null) {
            throw new FeedFetchException("URL has no host");
        }
        if (properties.allowPrivateNetworks()) {
            return;
        }
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException e) {
            throw new FeedFetchException("Host not found: " + host, e);
        }
        for (InetAddress address : addresses) {
            if (!AddressPolicy.isPublic(address)) {
                throw new FeedFetchException("Address not allowed: " + host + " resolves to a private or local network");
            }
        }
    }

    private HttpResponse<InputStream> send(URI uri, Map<String, String> extraHeaders) throws FeedFetchException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(properties.requestTimeout())
                .header("User-Agent", properties.userAgent())
                .header("Accept", "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.9, */*;q=0.5")
                .GET();
        if (extraHeaders != null) {
            extraHeaders.forEach(request::header);
        }
        try {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new FeedFetchException("Timed out fetching " + uri.getHost(), e, true);
        } catch (IOException e) {
            throw new FeedFetchException("Network error fetching " + uri.getHost() + ": " + e.getMessage(), e, true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FeedFetchException("Fetch interrupted", e);
        }
    }

    private byte[] readCapped(InputStream in) throws FeedFetchException {
        long max = properties.maxBytes();
        try (in) {
            byte[] data = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, max + 1));
            if (data.length > max) {
                throw new FeedFetchException("Response is larger than " + (max / (1024 * 1024)) + " MB");
            }
            return data;
        } catch (IOException e) {
            throw new FeedFetchException("Error reading response: " + e.getMessage(), e, true);
        }
    }

    private static URI parse(String url) throws FeedFetchException {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                throw new FeedFetchException("Only http and https URLs can be fetched");
            }
            if (uri.getRawUserInfo() != null) {
                throw new FeedFetchException("URLs with credentials are not allowed");
            }
            return uri;
        } catch (URISyntaxException e) {
            throw new FeedFetchException("Invalid URL", e);
        }
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }
}
