package com.jlearning.infrastructure.feed;

import com.jlearning.core.catalog.port.YouTubeChannelResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the channel ID of a handle, custom or user URL by reading the channel page, which needs no
 * API key (NFR-10). The page links to its canonical {@code /channel/UC…} URL.
 */
@Component
public class YouTubePageChannelResolver implements YouTubeChannelResolver {

    private static final Logger log = LoggerFactory.getLogger(YouTubePageChannelResolver.class);
    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("<link rel=\"canonical\" href=\"https://www\\.youtube\\.com/channel/(UC[A-Za-z0-9_-]{22})\""),
            Pattern.compile("<meta itemprop=\"(?:identifier|channelId)\" content=\"(UC[A-Za-z0-9_-]{22})\""),
            Pattern.compile("\"externalId\":\"(UC[A-Za-z0-9_-]{22})\""),
            Pattern.compile("\"channelId\":\"(UC[A-Za-z0-9_-]{22})\""));

    private final SafeHttpFetcher fetcher;

    public YouTubePageChannelResolver(SafeHttpFetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Override
    public Optional<String> resolveChannelId(String channelUrl) {
        try {
            // Accept-Language and the consent cookie avoid the EU consent interstitial.
            SafeHttpFetcher.FetchResponse response = fetcher.get(channelUrl,
                    Map.of("Accept-Language", "en", "Cookie", "CONSENT=YES+1"));
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return extractChannelId(new String(response.body(), StandardCharsets.UTF_8));
        } catch (FeedFetchException e) {
            log.info("Could not resolve YouTube channel {}: {}", channelUrl, e.getMessage());
            return Optional.empty();
        }
    }

    static Optional<String> extractChannelId(String html) {
        for (Pattern pattern : PATTERNS) {
            Matcher matcher = pattern.matcher(html);
            if (matcher.find()) {
                return Optional.of(matcher.group(1));
            }
        }
        return Optional.empty();
    }
}
