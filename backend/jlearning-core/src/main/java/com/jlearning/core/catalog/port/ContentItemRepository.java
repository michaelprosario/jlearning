package com.jlearning.core.catalog.port;

import com.jlearning.core.catalog.domain.ContentItem;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ContentItemRepository {

    Optional<ContentItem> findById(UUID id);

    /** The source's items with these external IDs, keyed by external ID. Missing IDs are left out. */
    Map<String, ContentItem> findBySourceIdAndExternalIds(UUID sourceId, Collection<String> externalIds);

    long countBySourceId(UUID sourceId);

    /**
     * @throws com.jlearning.core.shared.UniqueConstraintViolationException when another item already
     *         has this {@code (sourceId, externalId)}
     * @throws com.jlearning.core.shared.StaleEntityException if the item changed since it was loaded
     */
    ContentItem save(ContentItem item);
}
