package com.jlearning.core.catalog.port;

import com.jlearning.core.catalog.domain.ContentItem;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ContentItemRepository {

    Optional<ContentItem> findById(UUID id);

    /** The source's items with these external IDs, keyed by external ID. Missing IDs are left out. */
    Map<String, ContentItem> findBySourceIdAndExternalIds(UUID sourceId, Collection<String> externalIds);

    long countBySourceId(UUID sourceId);

    /** These items, in no particular order. Missing IDs are left out. */
    List<ContentItem> findByIds(Collection<UUID> ids);

    /**
     * ING-05 backlog: up to {@code limit} items flagged {@code needsEmbedding}, ordered by ID, after
     * {@code afterId} (null to start at the beginning). The keyset cursor lets a pass walk the backlog
     * while it clears flags, without skipping or repeating items.
     */
    List<ContentItem> findNeedingEmbedding(UUID afterId, int limit);

    /** Every item, ordered by ID, after {@code afterId} (null to start at the beginning). */
    List<ContentItem> findPage(UUID afterId, int limit);

    /**
     * Clears {@code needsEmbedding}, but only if the item's content hash is still {@code contentHash}.
     * If ingestion changed the item since it was read, the flag stays set. Doesn't change the item's
     * version, so it never conflicts with a concurrent save.
     */
    void markEmbedded(UUID id, String contentHash);

    long countNeedingEmbedding();

    long countAll();

    /**
     * @throws com.jlearning.core.shared.UniqueConstraintViolationException when another item already
     *         has this {@code (sourceId, externalId)}
     * @throws com.jlearning.core.shared.StaleEntityException if the item changed since it was loaded
     */
    ContentItem save(ContentItem item);
}
