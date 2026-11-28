package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.OTHER_LEARNER;
import static org.assertj.core.api.Assertions.assertThat;

class GetRecentPodcastsHandlerTest {

    private LearnerCatalogFixture f;
    private GetRecentPodcastsHandler handler;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        handler = new GetRecentPodcastsHandler(f.catalog, f.bookmarks);
    }

    @Test
    void listsNewestFirstWithThisLearnersBookmarks() {
        ContentSource radio = f.source("SE Radio");
        ContentItem older = f.audio(radio, "Older", 5);
        ContentItem newest = f.audio(radio, "Newest", 0);
        ContentItem middle = f.audio(radio, "Middle", 2);
        f.bookmarks.save(Bookmark.create(UUID.randomUUID(), LEARNER, middle.getId(), NOW));
        f.bookmarks.save(Bookmark.create(UUID.randomUUID(), OTHER_LEARNER, older.getId(), NOW));

        Result<PageResult<PodcastListItem>> result = handler.handle(new GetRecentPodcastsQuery(LEARNER, null, null));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id)
                .containsExactly(newest.getId(), middle.getId(), older.getId());
        assertThat(result.getValue().items()).extracting(PodcastListItem::bookmarked)
                .containsExactly(false, true, false);
    }

    @Test
    void leavesOutHiddenItemsAndInactiveSources() {
        ContentSource active = f.source("Active");
        ContentSource inactive = f.source("Inactive");
        f.audio(active, "Hidden", 0).hide(NOW);
        f.audio(inactive, "From inactive", 0);
        inactive.deactivate(NOW);
        ContentItem shown = f.audio(active, "Shown", 1);

        Result<PageResult<PodcastListItem>> result = handler.handle(new GetRecentPodcastsQuery(LEARNER, 0, 20));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(shown.getId());
        assertThat(result.getValue().totalItems()).isEqualTo(1);
    }

    @Test
    void pagesThroughTheList() {
        ContentSource radio = f.source("SE Radio");
        for (int i = 0; i < 5; i++) {
            f.audio(radio, "Episode " + i, i);
        }

        PageResult<PodcastListItem> second = handler.handle(new GetRecentPodcastsQuery(LEARNER, 1, 2)).getValue();

        assertThat(second.items()).extracting(PodcastListItem::title).containsExactly("Episode 2", "Episode 3");
        assertThat(second.totalItems()).isEqualTo(5);
        assertThat(second.totalPages()).isEqualTo(3);
    }

    @Test
    void explainsAnEmptyCatalog() {
        Result<PageResult<PodcastListItem>> result = handler.handle(new GetRecentPodcastsQuery(LEARNER, null, null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().items()).isEmpty();
        assertThat(result.getMessages()).containsExactly(GetRecentPodcastsHandler.EMPTY);
    }

    @Test
    void requiresASignedInLearner() {
        assertThat(handler.handle(new GetRecentPodcastsQuery(null, null, null)).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
