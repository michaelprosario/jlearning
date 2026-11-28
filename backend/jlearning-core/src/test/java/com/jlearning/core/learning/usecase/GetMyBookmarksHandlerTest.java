package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.OTHER_LEARNER;
import static org.assertj.core.api.Assertions.assertThat;

class GetMyBookmarksHandlerTest {

    private LearnerCatalogFixture f;
    private AddBookmarkHandler add;
    private RemoveBookmarkHandler remove;
    private GetMyBookmarksHandler handler;
    private ContentSource source;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        add = new AddBookmarkHandler(f.catalog, f.bookmarks, f.ids, f.clock);
        remove = new RemoveBookmarkHandler(f.bookmarks);
        handler = new GetMyBookmarksHandler(f.bookmarks, f.catalog);
        source = f.source("SE Radio");
    }

    private void bookmark(ContentItem item) {
        add.handle(new AddBookmarkCommand(LEARNER, item.getId()));
        f.clock.advance(Duration.ofMinutes(1));
    }

    private PageResult<PodcastListItem> list(int page, int pageSize) {
        Result<PageResult<PodcastListItem>> result = handler.handle(new GetMyBookmarksQuery(LEARNER, page, pageSize));
        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        return result.getValue();
    }

    @Test
    void listsMostRecentlyBookmarkedFirst() {
        ContentItem a = f.audio(source, "A", 1);
        ContentItem b = f.audio(source, "B", 9);
        ContentItem c = f.audio(source, "C", 3);
        bookmark(b);
        bookmark(a);
        bookmark(c);
        add.handle(new AddBookmarkCommand(OTHER_LEARNER, b.getId()));

        PageResult<PodcastListItem> page = list(0, 20);

        assertThat(page.items()).extracting(PodcastListItem::title).containsExactly("C", "A", "B");
        assertThat(page.items()).allMatch(PodcastListItem::bookmarked);
        assertThat(page.items().getFirst().sourceName()).isEqualTo("SE Radio");
    }

    @Test
    void removingABookmarkTakesItOffTheList() {
        ContentItem a = f.audio(source, "A", 1);
        ContentItem b = f.audio(source, "B", 1);
        bookmark(a);
        bookmark(b);

        remove.handle(new RemoveBookmarkCommand(LEARNER, a.getId()));

        assertThat(list(0, 20).items()).extracting(PodcastListItem::title).containsExactly("B");
    }

    @Test
    void leavesOutHiddenItemsAndInactiveSourcesButKeepsTheBookmarks() {
        ContentSource inactive = f.source("Inactive");
        ContentItem shown = f.audio(source, "Shown", 1);
        ContentItem hidden = f.audio(source, "Hidden", 1);
        ContentItem fromInactive = f.audio(inactive, "From inactive", 1);
        bookmark(shown);
        bookmark(hidden);
        bookmark(fromInactive);
        hidden.hide(NOW);
        inactive.deactivate(NOW);

        PageResult<PodcastListItem> page = list(0, 20);

        assertThat(page.items()).extracting(PodcastListItem::title).containsExactly("Shown");
        assertThat(page.totalItems()).isEqualTo(1);
        assertThat(f.bookmarks.countFor(LEARNER)).isEqualTo(3);

        inactive.reactivate(NOW);
        assertThat(list(0, 20).items()).extracting(PodcastListItem::title).containsExactly("From inactive", "Shown");
    }

    @Test
    void pagesCountOnlyVisibleBookmarks() {
        for (int i = 0; i < 5; i++) {
            bookmark(f.audio(source, "Episode " + i, 1));
        }
        ContentItem hidden = f.audio(source, "Hidden", 1);
        bookmark(hidden);
        hidden.hide(NOW);

        PageResult<PodcastListItem> second = list(1, 2);

        assertThat(second.items()).extracting(PodcastListItem::title).containsExactly("Episode 2", "Episode 1");
        assertThat(second.totalItems()).isEqualTo(5);
        assertThat(list(5, 2).items()).isEmpty();
    }

    @Test
    void explainsAnEmptyList() {
        Result<PageResult<PodcastListItem>> result = handler.handle(new GetMyBookmarksQuery(LEARNER, null, null));

        assertThat(result.getValue().items()).isEmpty();
        assertThat(result.getMessages()).containsExactly(GetMyBookmarksHandler.EMPTY);
    }

    @Test
    void requiresASignedInLearner() {
        assertThat(handler.handle(new GetMyBookmarksQuery(null, null, null)).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
