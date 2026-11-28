package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.learning.usecase.PlayerView.PlayerType;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static org.assertj.core.api.Assertions.assertThat;

class GetPodcastDetailsHandlerTest {

    private LearnerCatalogFixture f;
    private GetPodcastDetailsHandler handler;
    private ContentSource source;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        handler = new GetPodcastDetailsHandler(f.catalog, f.bookmarks);
        source = f.source("SE Radio");
    }

    private PodcastDetails details(ContentItem item) {
        Result<PodcastDetails> result = handler.handle(new GetPodcastDetailsQuery(LEARNER, item.getId()));
        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        return result.getValue();
    }

    @Test
    void showsTheDetailsPageFields() {
        ContentItem item = f.audio(source, "Clean Architecture", 1);
        f.bookmarks.save(Bookmark.create(UUID.randomUUID(), LEARNER, item.getId(), NOW));

        PodcastDetails d = details(item);

        assertThat(d.title()).isEqualTo("Clean Architecture");
        assertThat(d.sourceId()).isEqualTo(source.getId());
        assertThat(d.sourceName()).isEqualTo("SE Radio");
        assertThat(d.contentDate()).isEqualTo(item.getContentDate());
        assertThat(d.description()).isEqualTo("<p>About Clean Architecture</p>");
        assertThat(d.originalUrl()).isEqualTo(item.getOriginalUrl());
        assertThat(d.tags()).containsExactly("java");
        assertThat(d.bookmarked()).isTrue();
    }

    @Test
    void youTubeItemsGetAnEmbeddedPlayer() {
        ContentItem item = f.item(source, "Talk", 1, Playback.youTube("dQw4w9WgXcQ"));

        PodcastDetails d = details(item);

        assertThat(d.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(d.player()).isEqualTo(
                new PlayerView(PlayerType.YOUTUBE, "https://www.youtube.com/embed/dQw4w9WgXcQ", null));
    }

    @Test
    void audioEnclosuresGetAnAudioPlayer() {
        ContentItem item = f.item(source, "Episode", 1,
                Playback.enclosure("https://cdn.example.com/ep.mp3", "audio/mpeg", 10L));

        assertThat(details(item).player())
                .isEqualTo(new PlayerView(PlayerType.AUDIO, "https://cdn.example.com/ep.mp3", "audio/mpeg"));
    }

    @Test
    void videoEnclosuresGetAVideoPlayer() {
        ContentItem item = f.item(source, "Screencast", 1,
                Playback.enclosure("https://cdn.example.com/ep.mp4", "video/mp4", 10L));

        assertThat(details(item).player())
                .isEqualTo(new PlayerView(PlayerType.VIDEO, "https://cdn.example.com/ep.mp4", "video/mp4"));
    }

    @Test
    void itemsWithoutMediaOnlyOfferTheOriginalLink() {
        ContentItem item = f.item(source, "Blog post", 1, Playback.linkOnly());

        PodcastDetails d = details(item);

        assertThat(d.player().type()).isEqualTo(PlayerType.NONE);
        assertThat(d.player().src()).isNull();
        assertThat(d.originalUrl()).isNotNull();
        assertThat(d.bookmarked()).isFalse();
    }

    @Test
    void hiddenMissingAndInactiveSourceItemsAreAllNotFound() {
        ContentItem hidden = f.audio(source, "Hidden", 1);
        hidden.hide(NOW);
        ContentSource inactive = f.source("Inactive");
        ContentItem fromInactive = f.audio(inactive, "From inactive", 1);
        inactive.deactivate(NOW);

        for (UUID id : new UUID[] {hidden.getId(), fromInactive.getId(), UUID.randomUUID()}) {
            Result<PodcastDetails> result = handler.handle(new GetPodcastDetailsQuery(LEARNER, id));
            assertThat(result.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
            assertThat(result.getMessages()).containsExactly(GetPodcastDetailsHandler.NOT_FOUND);
        }
    }

    @Test
    void validatesTheQuery() {
        assertThat(handler.handle(new GetPodcastDetailsQuery(LEARNER, null)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("podcastId");
        assertThat(handler.handle(new GetPodcastDetailsQuery(null, UUID.randomUUID())).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
