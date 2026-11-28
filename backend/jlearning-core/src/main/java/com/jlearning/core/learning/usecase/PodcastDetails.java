package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.learning.port.ListedPodcast;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * LRN-08 details page. {@code description} is HTML that ingestion already sanitized (ING-03).
 * {@code originalUrl} is the fallback "open original" link and may be null when the feed had none.
 */
public record PodcastDetails(UUID id, String title, UUID sourceId, String sourceName, Instant contentDate,
                             String description, MediaType mediaType, PlayerView player, String originalUrl,
                             String thumbnailUrl, Long durationSeconds, List<String> tags, boolean bookmarked) {

    static PodcastDetails from(ListedPodcast listed, boolean bookmarked) {
        ContentItem item = listed.item();
        return new PodcastDetails(item.getId(), item.getTitle(), item.getSourceId(), listed.sourceName(),
                item.getContentDate(), item.getDescription(), item.getMediaType(),
                PlayerView.from(item.getPlayback()), item.getOriginalUrl(), item.getThumbnailUrl(),
                item.getDuration() == null ? null : item.getDuration().toSeconds(),
                List.copyOf(item.getTags()), bookmarked);
    }
}
