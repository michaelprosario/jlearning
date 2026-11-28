package com.jlearning.core.learning.port;

import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read port for what learners may see. Every method returns only <b>learner-visible</b> items: the
 * item is not hidden by an admin and its content source is active ("Common list item" rules).
 */
public interface PodcastCatalog {

    /**
     * LRN-03. With a keyword, matches title, description, source name and tags, ordered by relevance
     * and then newest first. Without one, ordered newest first. Null filters mean "any".
     */
    PageResult<ListedPodcast> search(SearchCriteria criteria, PageRequest page);

    /** LRN-04: newest content date first. */
    PageResult<ListedPodcast> recent(PageRequest page);

    /** LRN-08: one item, with its full description. */
    Optional<ListedPodcast> findVisible(UUID contentItemId);

    /** The visible items among {@code contentItemIds}, in no particular order. */
    List<ListedPodcast> findVisibleByIds(Collection<UUID> contentItemIds);

    /** The IDs among {@code contentItemIds} that are visible. Cheaper than loading the items. */
    Set<UUID> filterVisible(Collection<UUID> contentItemIds);

    record SearchCriteria(String keyword, UUID sourceId, MediaType mediaType) {
    }
}
