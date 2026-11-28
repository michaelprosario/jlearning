package com.jlearning.core.catalog.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlaybackTest {

    @Test
    void youTubeVideosAreEmbeddedVideo() {
        Playback p = Playback.youTube("vid00000001");

        assertThat(p.kind()).isEqualTo(PlaybackKind.YOUTUBE_EMBED);
        assertThat(p.embedUrl()).isEqualTo("https://www.youtube.com/embed/vid00000001");
        assertThat(p.mediaType()).isEqualTo(MediaType.VIDEO);
    }

    @Test
    void aMalformedYouTubeIdIsLinkOnly() {
        assertThat(Playback.youTube("bad id/../x").kind()).isEqualTo(PlaybackKind.LINK_ONLY);
        assertThat(Playback.youTube(null).mediaType()).isEqualTo(MediaType.NONE);
    }

    @Test
    void mediaTypeComesFromTheEnclosureMimeType() {
        assertThat(Playback.enclosure("https://cdn.example.com/a.bin", "audio/mpeg", 10L).mediaType())
                .isEqualTo(MediaType.AUDIO);
        assertThat(Playback.enclosure("https://cdn.example.com/a.bin", "Video/MP4; codecs=avc1", 10L).mediaType())
                .isEqualTo(MediaType.VIDEO);
    }

    @Test
    void aMissingMimeTypeIsGuessedFromTheFileExtension() {
        Playback p = Playback.enclosure("https://cdn.example.com/ep1.m4a?token=abc", null, null);

        assertThat(p.mimeType()).isEqualTo("audio/mp4");
        assertThat(p.mediaType()).isEqualTo(MediaType.AUDIO);
    }

    @Test
    void nonMediaEnclosuresAndUnsafeUrlsAreLinkOnly() {
        assertThat(Playback.enclosure("https://cdn.example.com/notes.pdf", "application/pdf", 10L).kind())
                .isEqualTo(PlaybackKind.LINK_ONLY);
        assertThat(Playback.enclosure("javascript:alert(1)", "audio/mpeg", 10L).kind())
                .isEqualTo(PlaybackKind.LINK_ONLY);
        assertThat(Playback.enclosure("/relative/ep.mp3", "audio/mpeg", 10L).kind())
                .isEqualTo(PlaybackKind.LINK_ONLY);
    }

    @Test
    void nonPositiveLengthsAreDropped() {
        assertThat(Playback.enclosure("https://cdn.example.com/a.mp3", "audio/mpeg", 0L).lengthBytes()).isNull();
    }

    @Test
    void onlyAbsoluteHttpLinksAreKept() {
        assertThat(WebLinks.httpUrlOrNull(" https://example.com/ep ")).isEqualTo("https://example.com/ep");
        assertThat(WebLinks.httpUrlOrNull("data:text/html,hi")).isNull();
        assertThat(WebLinks.httpUrlOrNull("https://user:pw@example.com/")).isNull();
        assertThat(WebLinks.httpUrlOrNull("http:///no-host")).isNull();
        assertThat(WebLinks.httpUrlOrNull(null)).isNull();
    }
}
