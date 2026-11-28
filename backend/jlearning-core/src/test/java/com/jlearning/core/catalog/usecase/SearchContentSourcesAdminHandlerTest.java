package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SearchContentSourcesAdminHandlerTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private InMemoryContentSourceRepository sources;
    private SearchContentSourcesAdminHandler handler;

    @BeforeEach
    void setUp() {
        sources = new InMemoryContentSourceRepository();
        handler = new SearchContentSourcesAdminHandler(sources);
        add("Java Talks", SourceType.YOUTUBE_CHANNEL, true);
        add("SE Radio", SourceType.RSS, true);
        add("Old Feed", SourceType.ATOM, false);
    }

    private void add(String name, SourceType type, boolean active) {
        ContentSource s = ContentSource.create(UUID.randomUUID(), name, null, type,
                new FeedLocator(name, "https://example.com/" + name.hashCode()), true, NOW);
        if (!active) {
            s.deactivate(NOW);
        }
        sources.save(s);
    }

    @Test
    void listsAllSourcesIncludingInactiveWithDefaultPaging() {
        Result<PageResult<ContentSourceView>> result = handler.handle(null);

        assertThat(result.getValue().items()).extracting(ContentSourceView::name)
                .containsExactly("Java Talks", "Old Feed", "SE Radio");
        assertThat(sources.lastPage.pageSize()).isEqualTo(20);
    }

    @Test
    void filtersByKeywordTypeAndStatus() {
        assertThat(handler.handle(new SearchContentSourcesAdminQuery(" radio ", null, null, 0, 10))
                .getValue().items()).extracting(ContentSourceView::name).containsExactly("SE Radio");
        assertThat(sources.lastCriteria.keyword()).isEqualTo("radio");

        assertThat(handler.handle(new SearchContentSourcesAdminQuery(null, "atom", "inactive", null, null))
                .getValue().items()).extracting(ContentSourceView::status).containsExactly(SourceStatus.INACTIVE);
    }

    @Test
    void unknownFiltersAreValidationErrors() {
        Result<PageResult<ContentSourceView>> result =
                handler.handle(new SearchContentSourcesAdminQuery(null, "PODCAST", "DELETED", null, null));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field)
                .containsExactlyInAnyOrder("sourceType", "status");
    }

    @Test
    void pageSizeIsCapped() {
        handler.handle(new SearchContentSourcesAdminQuery(null, null, null, -3, 5000));
        assertThat(sources.lastPage.page()).isZero();
        assertThat(sources.lastPage.pageSize()).isEqualTo(100);
    }
}
