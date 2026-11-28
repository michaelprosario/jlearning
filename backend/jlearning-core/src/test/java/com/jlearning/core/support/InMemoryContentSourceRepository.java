package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class InMemoryContentSourceRepository implements ContentSourceRepository {

    public final Map<UUID, ContentSource> sources = new LinkedHashMap<>();
    public Criteria lastCriteria;
    public PageRequest lastPage;

    @Override
    public Optional<ContentSource> findById(UUID id) {
        return Optional.ofNullable(sources.get(id));
    }

    @Override
    public boolean existsByNameKey(String nameKey, UUID excludeId) {
        return sources.values().stream()
                .anyMatch(s -> s.getNameKey().equals(nameKey) && !s.getId().equals(excludeId));
    }

    @Override
    public boolean existsByFeedLocator(String feedLocator, UUID excludeId) {
        return sources.values().stream()
                .anyMatch(s -> s.getFeedLocator().value().equals(feedLocator) && !s.getId().equals(excludeId));
    }

    @Override
    public ContentSource save(ContentSource source) {
        sources.put(source.getId(), source);
        return source;
    }

    @Override
    public PageResult<ContentSource> search(Criteria criteria, PageRequest page) {
        lastCriteria = criteria;
        lastPage = page;
        List<ContentSource> matches = sources.values().stream()
                .filter(s -> criteria.type() == null || s.getType() == criteria.type())
                .filter(s -> criteria.status() == null || s.getStatus() == criteria.status())
                .filter(s -> criteria.keyword() == null
                        || s.getNameKey().contains(criteria.keyword().toLowerCase(Locale.ROOT))
                        || Objects.toString(s.getDescription(), "").toLowerCase(Locale.ROOT)
                        .contains(criteria.keyword().toLowerCase(Locale.ROOT)))
                .sorted(Comparator.comparing(ContentSource::getNameKey))
                .toList();
        List<ContentSource> slice = matches.stream()
                .skip((long) page.page() * page.pageSize()).limit(page.pageSize()).toList();
        return new PageResult<>(slice, page.page(), page.pageSize(), matches.size());
    }
}
