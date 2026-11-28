package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.OTHER_LEARNER;
import static org.assertj.core.api.Assertions.assertThat;

class BookmarkHandlersTest {

    private LearnerCatalogFixture f;
    private AddBookmarkHandler add;
    private RemoveBookmarkHandler remove;
    private GetPodcastDetailsHandler details;
    private ContentSource source;
    private ContentItem item;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        add = new AddBookmarkHandler(f.catalog, f.bookmarks, f.ids, f.clock);
        remove = new RemoveBookmarkHandler(f.bookmarks);
        details = new GetPodcastDetailsHandler(f.catalog, f.bookmarks);
        source = f.source("SE Radio");
        item = f.audio(source, "Clean Architecture", 1);
    }

    private boolean bookmarkedOnDetailsPage() {
        return details.handle(new GetPodcastDetailsQuery(LEARNER, item.getId())).getValue().bookmarked();
    }

    @Test
    void addingABookmarkShowsTheBookmarkedState() {
        Result<BookmarkState> result = add.handle(new AddBookmarkCommand(LEARNER, item.getId()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue()).isEqualTo(new BookmarkState(item.getId(), true));
        assertThat(f.bookmarks.bookmarks.values()).singleElement().satisfies(b -> {
            assertThat(b.getUserId()).isEqualTo(LEARNER);
            assertThat(b.getContentItemId()).isEqualTo(item.getId());
            assertThat(b.getCreatedAt()).isEqualTo(NOW);
        });
        assertThat(bookmarkedOnDetailsPage()).isTrue();
    }

    @Test
    void bookmarkingTwiceDoesNotCreateADuplicate() {
        add.handle(new AddBookmarkCommand(LEARNER, item.getId()));
        Result<BookmarkState> again = add.handle(new AddBookmarkCommand(LEARNER, item.getId()));

        assertThat(again.isSuccess()).isTrue();
        assertThat(again.getValue().bookmarked()).isTrue();
        assertThat(f.bookmarks.countFor(LEARNER)).isEqualTo(1);
    }

    @Test
    void aConcurrentDuplicateStillSucceeds() {
        f.bookmarks.raceOnNextSave = true;

        Result<BookmarkState> result = add.handle(new AddBookmarkCommand(LEARNER, item.getId()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(f.bookmarks.countFor(LEARNER)).isEqualTo(1);
    }

    @Test
    void eachLearnerHasTheirOwnBookmarks() {
        add.handle(new AddBookmarkCommand(OTHER_LEARNER, item.getId()));

        assertThat(bookmarkedOnDetailsPage()).isFalse();
    }

    @Test
    void cannotBookmarkWhatTheLearnerCannotSee() {
        item.hide(NOW);

        Result<BookmarkState> hidden = add.handle(new AddBookmarkCommand(LEARNER, item.getId()));
        Result<BookmarkState> missing = add.handle(new AddBookmarkCommand(LEARNER, UUID.randomUUID()));

        assertThat(hidden.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(missing.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(f.bookmarks.bookmarks).isEmpty();
    }

    @Test
    void removingABookmarkTogglesItOffAndIsIdempotent() {
        add.handle(new AddBookmarkCommand(LEARNER, item.getId()));

        Result<BookmarkState> first = remove.handle(new RemoveBookmarkCommand(LEARNER, item.getId()));
        Result<BookmarkState> second = remove.handle(new RemoveBookmarkCommand(LEARNER, item.getId()));

        assertThat(first.getValue()).isEqualTo(new BookmarkState(item.getId(), false));
        assertThat(second.isSuccess()).isTrue();
        assertThat(bookmarkedOnDetailsPage()).isFalse();
    }

    @Test
    void aBookmarkOfAHiddenItemCanStillBeRemoved() {
        add.handle(new AddBookmarkCommand(LEARNER, item.getId()));
        item.hide(NOW);

        assertThat(remove.handle(new RemoveBookmarkCommand(LEARNER, item.getId())).isSuccess()).isTrue();
        assertThat(f.bookmarks.bookmarks).isEmpty();
    }

    @Test
    void bookmarksSurviveReIngestion() {
        add.handle(new AddBookmarkCommand(LEARNER, item.getId()));
        FeedEntry changed = new FeedEntry(item.getExternalId(), "Clean Architecture (remastered)", null, null,
                item.getContentDate(), Playback.enclosure("https://cdn.example.com/new.mp3", "audio/mpeg", 5L),
                item.getOriginalUrl(), null, null, Set.of("java"));

        item.applyFeedEntry(changed, NOW);
        f.items.save(item);

        PodcastDetails d = details.handle(new GetPodcastDetailsQuery(LEARNER, item.getId())).getValue();
        assertThat(d.title()).isEqualTo("Clean Architecture (remastered)");
        assertThat(d.bookmarked()).isTrue();
    }

    @Test
    void validatesCommands() {
        assertThat(add.handle(new AddBookmarkCommand(LEARNER, null)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("podcastId");
        assertThat(remove.handle(new RemoveBookmarkCommand(LEARNER, null)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("podcastId");
        assertThat(add.handle(new AddBookmarkCommand(null, item.getId())).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(remove.handle(null).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
