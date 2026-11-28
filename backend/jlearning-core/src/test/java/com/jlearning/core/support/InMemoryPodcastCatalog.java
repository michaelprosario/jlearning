package com.jlearning.core.support;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.ItemVisibility;
import com.jlearning.core.learning.port.ListedPodcast;
import com.jlearning.core.learning.port.PodcastCatalog;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Learner catalog over the in-memory item and source repositories. Keyword matching is a plain
 * substring check; relevance ranking is the real adapter's job.
 */
public class InMemoryPodcastCatalog implements PodcastCatalog {

    private final InMemoryContentItemRepository items;
    private final InMemoryContentSourceRepository sources;
    public SearchCriteria lastCriteria;
    public PageRequest lastPage;

    public InMemoryPodcastCatalog(InMemoryContentItemRepository items, InMemoryContentSourceRepository sources) {
        this.items = items;
        this.sources = sources;
    }

    @Override
    public PageResult<ListedPodcast> search(SearchCriteria criteria, PageRequest page) {
        lastCriteria = criteria;
        lastPage = page;
        return page(visible()
                .filter(i -> criteria.sourceId() == null || i.getSourceId().equals(criteria.sourceId()))
                .filter(i -> criteria.mediaType() == null || i.getMediaType() == criteria.mediaType())
                .filter(i -> criteria.keyword() == null || text(i).contains(criteria.keyword().toLowerCase(Locale.ROOT))),
                page);
    }

    @Override
    public PageResult<ListedPodcast> recent(PageRequest page) {
        lastPage = page;
        return page(visible(), page);
    }

    @Override
    public Optional<ListedPodcast> findVisible(UUID contentItemId) {
        return visible().filter(i -> i.getId().equals(contentItemId)).findFirst().map(this::listed);
    }

    @Override
    public List<ListedPodcast> findVisibleByIds(Collection<UUID> contentItemIds) {
        return visible().filter(i -> contentItemIds.contains(i.getId())).map(this::listed).toList();
    }

    @Override
    public Set<UUID> filterVisible(Collection<UUID> contentItemIds) {
        return visible().map(ContentItem::getId).filter(contentItemIds::contains).collect(Collectors.toSet());
    }

    private Stream<ContentItem> visible() {
        return items.items.values().stream()
                .filter(i -> i.getVisibility() == ItemVisibility.VISIBLE)
                .filter(i -> sources.findById(i.getSourceId()).map(ContentSource::isActive).orElse(false))
                .sorted(Comparator.comparing(ContentItem::getContentDate).reversed());
    }

    private PageResult<ListedPodcast> page(Stream<ContentItem> matches, PageRequest page) {
        List<ContentItem> all = matches.toList();
        List<ListedPodcast> slice = all.stream()
                .skip((long) page.page() * page.pageSize())
                .limit(page.pageSize())
                .map(this::listed)
                .toList();
        return new PageResult<>(slice, page.page(), page.pageSize(), all.size());
    }

    private ListedPodcast listed(ContentItem item) {
        return new ListedPodcast(item, sources.findById(item.getSourceId()).map(ContentSource::getName).orElse(null));
    }

    private String text(ContentItem i) {
        String sourceName = sources.findById(i.getSourceId()).map(ContentSource::getName).orElse("");
        return String.join(" ", i.getTitle(), Objects.toString(i.getDescriptionText(), ""), sourceName,
                String.join(" ", i.getTags())).toLowerCase(Locale.ROOT);
    }
}
