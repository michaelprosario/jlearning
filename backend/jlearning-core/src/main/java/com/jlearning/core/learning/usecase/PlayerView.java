package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.Playback;

/**
 * LRN-08: which player the details page shows. {@code YOUTUBE} is an embedded YouTube player,
 * {@code AUDIO} and {@code VIDEO} are HTML5 players for the enclosure, and {@code NONE} means the
 * item has no playable media, so only the "open original" link is shown.
 */
public record PlayerView(PlayerType type, String src, String mimeType) {

    public enum PlayerType {
        YOUTUBE,
        AUDIO,
        VIDEO,
        NONE
    }

    public static PlayerView from(Playback playback) {
        if (playback == null) {
            return none();
        }
        return switch (playback.kind()) {
            case YOUTUBE_EMBED -> new PlayerView(PlayerType.YOUTUBE,
                    Playback.YOUTUBE_EMBED_BASE + playback.youtubeVideoId(), null);
            case ENCLOSURE -> new PlayerView(
                    playback.mediaType() == MediaType.AUDIO ? PlayerType.AUDIO : PlayerType.VIDEO,
                    playback.enclosureUrl(), playback.mimeType());
            case LINK_ONLY -> none();
        };
    }

    private static PlayerView none() {
        return new PlayerView(PlayerType.NONE, null, null);
    }
}
