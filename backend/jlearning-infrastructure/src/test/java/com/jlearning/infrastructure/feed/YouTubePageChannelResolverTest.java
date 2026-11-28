package com.jlearning.infrastructure.feed;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YouTubePageChannelResolverTest {

    private static final String ID = "UCabcdefghijklmnopqrstuv";

    @Test
    void readsTheCanonicalChannelLink() {
        String html = "<html><head><link rel=\"canonical\" href=\"https://www.youtube.com/channel/" + ID
                + "\"></head></html>";
        assertThat(YouTubePageChannelResolver.extractChannelId(html)).contains(ID);
    }

    @Test
    void fallsBackToEmbeddedJson() {
        String html = "<script>var ytInitialData = {\"metadata\":{\"externalId\":\"" + ID + "\"}};</script>";
        assertThat(YouTubePageChannelResolver.extractChannelId(html)).contains(ID);
    }

    @Test
    void emptyWhenNoChannelIdIsPresent() {
        assertThat(YouTubePageChannelResolver.extractChannelId("<html>consent page</html>")).isEmpty();
    }
}
