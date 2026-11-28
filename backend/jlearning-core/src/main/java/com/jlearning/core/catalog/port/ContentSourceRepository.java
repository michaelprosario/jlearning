package com.jlearning.core.catalog.port;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContentSourceRepository {

    Optional<ContentSource> findById(UUID id);

    /** True if another source (not {@code excludeId}) already uses this case-insensitive name. */
    boolean existsByNameKey(String nameKey, UUID excludeId);

    /** True if another source (not {@code excludeId}) already uses this normalized feed locator. */
    boolean existsByFeedLocator(String feedLocator, UUID excludeId);

    /**
     * @throws com.jlearning.core.shared.UniqueConstraintViolationException on a duplicate name or feed locator
     * @throws com.jlearning.core.shared.StaleEntityException if the source changed since it was loaded
     */
    ContentSource save(ContentSource source);

    /** Every active source with ingestion enabled, ordered by name (ING-01). */
    List<ContentSource> findIngestible();

    /** Admin search over all sources, including inactive ones, ordered by name. */
    PageResult<ContentSource> search(Criteria criteria, PageRequest page);

    /** {@code keyword} matches name and description; null fields mean "any". */
    record Criteria(String keyword, SourceType type, SourceStatus status) {
    }
}
