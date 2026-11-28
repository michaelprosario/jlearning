package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.shared.UniqueConstraintViolationException;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class InMemoryContentItemRepository implements ContentItemRepository {

    public final Map<UUID, ContentItem> items = new LinkedHashMap<>();
    public int saveCount;
    /** External IDs whose save throws, to simulate a storage error for one item. */
    public final Set<String> failingExternalIds = new HashSet<>();

    @Override
    public Optional<ContentItem> findById(UUID id) {
        return Optional.ofNullable(items.get(id));
    }

    @Override
    public Map<String, ContentItem> findBySourceIdAndExternalIds(UUID sourceId, Collection<String> externalIds) {
        Map<String, ContentItem> found = new LinkedHashMap<>();
        for (ContentItem item : items.values()) {
            if (item.getSourceId().equals(sourceId) && externalIds.contains(item.getExternalId())) {
                found.put(item.getExternalId(), item);
            }
        }
        return found;
    }

    @Override
    public long countBySourceId(UUID sourceId) {
        return items.values().stream().filter(i -> i.getSourceId().equals(sourceId)).count();
    }

    @Override
    public ContentItem save(ContentItem item) {
        if (failingExternalIds.contains(item.getExternalId())) {
            throw new IllegalStateException("disk full");
        }
        boolean duplicate = items.values().stream().anyMatch(i -> !i.getId().equals(item.getId())
                && i.getSourceId().equals(item.getSourceId()) && i.getExternalId().equals(item.getExternalId()));
        if (duplicate) {
            throw new UniqueConstraintViolationException("externalId", null);
        }
        saveCount++;
        items.put(item.getId(), item);
        return item;
    }

    public List<ContentItem> forSource(UUID sourceId) {
        return items.values().stream().filter(i -> i.getSourceId().equals(sourceId)).toList();
    }
}
