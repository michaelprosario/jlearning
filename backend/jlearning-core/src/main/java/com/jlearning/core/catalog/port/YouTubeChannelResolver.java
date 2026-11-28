package com.jlearning.core.catalog.port;

import java.util.Optional;

/** Port that turns a YouTube channel URL such as {@code https://www.youtube.com/@name} into a {@code UC…} channel ID. */
public interface YouTubeChannelResolver {

    Optional<String> resolveChannelId(String channelUrl);
}
