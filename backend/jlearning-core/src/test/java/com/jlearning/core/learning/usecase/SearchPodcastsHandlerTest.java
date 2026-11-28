package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static org.assertj.core.api.Assertions.assertThat;

class SearchPodcastsHandlerTest {

    private LearnerCatalogFixture f;
    private SearchPodcastsHandler handler;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        handler = new SearchPodcastsHandler(f.catalog, f.bookmarks);
    }

    @Test
    void returnsCommonListRowsWithBookmarkState() {
        ContentSource radio = f.source("SE Radio");
        ContentItem clean = f.audio(radio, "Clean Architecture", 1);
        f.audio(radio, "Kubernetes basics", 2);
        f.bookmarks.save(Bookmark.create(UUID.randomUUID(), LEARNER, clean.getId(), NOW));

        Result<PageResult<PodcastListItem>> result = handler.handle(
                new SearchPodcastsQuery(LEARNER, "  architecture ", null, null, null, null));

        assertThat(result.isSuccess()).isTrue();
        PageResult<PodcastListItem> page = result.getValue();
        assertThat(page.items()).singleElement().satisfies(row -> {
            assertThat(row.id()).isEqualTo(clean.getId());
            assertThat(row.title()).isEqualTo("Clean Architecture");
            assertThat(row.sourceName()).isEqualTo("SE Radio");
            assertThat(row.contentDate()).isEqualTo(clean.getContentDate());
            assertThat(row.mediaType()).isEqualTo(MediaType.AUDIO);
            assertThat(row.durationSeconds()).isEqualTo(42 * 60);
            assertThat(row.bookmarked()).isTrue();
        });
        assertThat(f.catalog.lastCriteria.keyword()).isEqualTo("architecture");
        assertThat(result.getMessages()).isEmpty();
    }

    @Test
    void passesSourceAndMediaTypeFilters() {
        ContentSource radio = f.source("SE Radio");
        ContentSource talks = f.source("Java Talks");
        f.audio(radio, "Java audio", 1);
        ContentItem video = f.item(talks, "Java video", 1, Playback.youTube("dQw4w9WgXcQ"));

        Result<PageResult<PodcastListItem>> result = handler.handle(
                new SearchPodcastsQuery(LEARNER, "java", talks.getId(), "video", 0, 20));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(video.getId());
        assertThat(f.catalog.lastCriteria.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(f.catalog.lastCriteria.sourceId()).isEqualTo(talks.getId());
    }

    @Test
    void neverShowsHiddenItemsOrItemsFromInactiveSources() {
        ContentSource active = f.source("Active");
        ContentSource inactive = f.source("Inactive");
        ContentItem hidden = f.audio(active, "Java hidden", 1);
        hidden.hide(NOW);
        f.audio(inactive, "Java from inactive", 1);
        inactive.deactivate(NOW);
        ContentItem shown = f.audio(active, "Java shown", 1);

        Result<PageResult<PodcastListItem>> result = handler.handle(
                new SearchPodcastsQuery(LEARNER, "java", null, null, null, null));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(shown.getId());
    }

    @Test
    void explainsWhenNothingMatches() {
        f.audio(f.source("SE Radio"), "Clean Architecture", 1);

        Result<PageResult<PodcastListItem>> result = handler.handle(
                new SearchPodcastsQuery(LEARNER, "cobol", null, null, null, null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().items()).isEmpty();
        assertThat(result.getMessages()).containsExactly(SearchPodcastsHandler.NO_MATCHES);
    }

    @Test
    void defaultsToPagesOfTwenty() {
        handler.handle(new SearchPodcastsQuery(LEARNER, "java", null, null, -3, 0));

        assertThat(f.catalog.lastPage.page()).isZero();
        assertThat(f.catalog.lastPage.pageSize()).isEqualTo(20);
    }

    @Test
    void rejectsAnUnknownMediaTypeAndAnOverlongKeyword() {
        Result<PageResult<PodcastListItem>> result = handler.handle(new SearchPodcastsQuery(
                LEARNER, "x".repeat(SearchPodcastsHandler.MAX_KEYWORD_LENGTH + 1), null, "PDF", null, null));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).extracting(e -> e.field()).containsExactly("keyword", "mediaType");
    }

    @Test
    void requiresASignedInLearner() {
        assertThat(handler.handle(new SearchPodcastsQuery(null, "java", null, null, null, null)).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(handler.handle(null).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
