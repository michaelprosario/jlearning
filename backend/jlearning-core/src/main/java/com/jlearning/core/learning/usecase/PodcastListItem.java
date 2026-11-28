package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.learning.port.ListedPodcast;

import java.time.Instant;
import java.util.UUID;

/**
 * The "common list item" row shared by search, recent, bookmarks and source podcast lists: title,
 * source, date, media type, and whether the learner has bookmarked it.
 */
public record PodcastListItem(UUID id, String title, UUID sourceId, String sourceName, Instant contentDate,
                              MediaType mediaType, String thumbnailUrl, Long durationSeconds,
                              boolean bookmarked) {

    static PodcastListItem from(ListedPodcast listed, boolean bookmarked) {
        ContentItem item = listed.item();
        return new PodcastListItem(item.getId(), item.getTitle(), item.getSourceId(), listed.sourceName(),
                item.getContentDate(), item.getMediaType(), item.getThumbnailUrl(),
                item.getDuration() == null ? null : item.getDuration().toSeconds(), bookmarked);
    }
}
