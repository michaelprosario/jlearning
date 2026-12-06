package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.MediaType;
import com.jlearning.core.catalog.domain.Playback;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.learning.domain.Bookmark;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.FakeEmbeddingProvider;
import com.jlearning.core.support.FakeVectorSearch;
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

    // Semantic search (LRN-03 P1)

    private FakeEmbeddingProvider provider;
    private FakeVectorSearch vectors;

    private SearchPodcastsHandler semanticHandler(boolean enabled) {
        provider = new FakeEmbeddingProvider();
        vectors = new FakeVectorSearch();
        return new SearchPodcastsHandler(f.catalog, f.bookmarks, provider, vectors, enabled);
    }

    private static SearchPodcastsQuery semantic(String keyword, UUID sourceId, String mediaType, Integer page,
                                                Integer pageSize) {
        return new SearchPodcastsQuery(LEARNER, keyword, sourceId, mediaType, page, pageSize, "semantic");
    }

    private void ranked(ContentItem... items) {
        double score = 0.99;
        for (ContentItem item : items) {
            vectors.matches.add(new VectorSearch.VectorMatch(item.getId(), score));
            score -= 0.01;
        }
    }

    @Test
    void semanticSearchReturnsItemsByMeaningBestFirst() {
        handler = semanticHandler(true);
        ContentSource radio = f.source("SE Radio");
        ContentItem ioc = f.audio(radio, "Inversion of control", 5);
        ContentItem di = f.audio(radio, "Dependency injection", 1);
        f.bookmarks.save(Bookmark.create(UUID.randomUUID(), LEARNER, ioc.getId(), NOW));
        ranked(ioc, di);

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic(" wiring objects ", null, null, null, null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(ioc.getId(), di.getId());
        assertThat(result.getValue().items().get(0).bookmarked()).isTrue();
        assertThat(result.getValue().items().get(0).sourceName()).isEqualTo("SE Radio");
        assertThat(result.getValue().totalItems()).isEqualTo(2);
        assertThat(provider.queryCalls).containsExactly("wiring objects");
        assertThat(vectors.lastModel).isEqualTo(FakeEmbeddingProvider.MODEL);
        assertThat(vectors.lastLimit).isEqualTo(SearchPodcastsHandler.MAX_SEMANTIC_RESULTS);
        assertThat(vectors.lastFilter.includeHidden()).isFalse();
        assertThat(f.catalog.lastCriteria).isNull();
    }

    @Test
    void semanticSearchAppliesSourceAndMediaTypeFilters() {
        handler = semanticHandler(true);
        ContentSource talks = f.source("Java Talks");
        ContentItem audio = f.audio(talks, "Java audio", 1);
        ContentItem video = f.item(talks, "Java video", 1, Playback.youTube("dQw4w9WgXcQ"));
        ranked(audio, video);

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic("java", talks.getId(), "VIDEO", null, null));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(video.getId());
        assertThat(result.getValue().totalItems()).isEqualTo(1);
        assertThat(vectors.lastFilter.sourceId()).isEqualTo(talks.getId());
    }

    @Test
    void semanticSearchLeavesOutItemsLearnersCannotSee() {
        handler = semanticHandler(true);
        ContentSource active = f.source("Active");
        ContentItem hidden = f.audio(active, "Hidden", 1);
        hidden.hide(NOW);
        ContentItem shown = f.audio(active, "Shown", 1);
        ranked(hidden, shown);
        vectors.matches.add(new VectorSearch.VectorMatch(UUID.randomUUID(), 0.5)); // embedding without an item

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic("anything", null, null, null, null));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(shown.getId());
    }

    @Test
    void semanticSearchPagesThroughTheRankedItems() {
        handler = semanticHandler(true);
        ContentSource radio = f.source("SE Radio");
        ContentItem a = f.audio(radio, "A", 1);
        ContentItem b = f.audio(radio, "B", 1);
        ContentItem c = f.audio(radio, "C", 1);
        ranked(a, b, c);

        PageResult<PodcastListItem> second = handler.handle(semantic("letters", null, null, 1, 2)).getValue();
        PageResult<PodcastListItem> past = handler.handle(semantic("letters", null, null, 5, 2)).getValue();

        assertThat(second.items()).extracting(PodcastListItem::id).containsExactly(c.getId());
        assertThat(second.page()).isEqualTo(1);
        assertThat(second.totalItems()).isEqualTo(3);
        assertThat(past.items()).isEmpty();
        assertThat(past.totalItems()).isEqualTo(3);
    }

    @Test
    void semanticSearchExplainsWhenNothingMatches() {
        handler = semanticHandler(true);

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic("cobol", null, null, null, null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessages()).containsExactly(SearchPodcastsHandler.NO_MATCHES);
    }

    @Test
    void semanticSearchIsUnavailableWhenTurnedOff() {
        handler = semanticHandler(false);

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic("java", null, null, null, null));

        assertThat(handler.semanticSearchAvailable()).isFalse();
        assertThat(result.getErrorType()).isEqualTo(ErrorType.UNAVAILABLE);
        assertThat(result.getMessages()).containsExactly(SearchPodcastsHandler.SEMANTIC_OFF);
        assertThat(provider.queryCalls).isEmpty();
    }

    @Test
    void semanticSearchIsUnavailableWhenEmbeddingsAreOff() {
        handler = semanticHandler(true);
        provider.enabled = false;

        assertThat(handler.semanticSearchAvailable()).isFalse();
        assertThat(handler.handle(semantic("java", null, null, null, null)).getErrorType())
                .isEqualTo(ErrorType.UNAVAILABLE);
    }

    @Test
    void semanticSearchIsUnavailableWhileTheIndexIsBuilding() {
        handler = semanticHandler(true);
        vectors.status = VectorSearch.VectorIndexStatus.BUILDING;

        Result<PageResult<PodcastListItem>> result = handler.handle(semantic("java", null, null, null, null));

        assertThat(handler.semanticSearchAvailable()).isTrue();
        assertThat(result.getErrorType()).isEqualTo(ErrorType.UNAVAILABLE);
        assertThat(result.getMessages()).containsExactly(SearchPodcastsHandler.SEMANTIC_INDEX_NOT_READY);
    }

    @Test
    void keywordSearchStillWorksWhenSemanticSearchIsOn() {
        handler = semanticHandler(true);
        ContentItem clean = f.audio(f.source("SE Radio"), "Clean Architecture", 1);

        Result<PageResult<PodcastListItem>> result = handler.handle(
                new SearchPodcastsQuery(LEARNER, "architecture", null, null, null, null, "KEYWORD"));

        assertThat(result.getValue().items()).extracting(PodcastListItem::id).containsExactly(clean.getId());
        assertThat(provider.queryCalls).isEmpty();
    }

    @Test
    void semanticSearchNeedsAKeywordAndAKnownMode() {
        handler = semanticHandler(true);

        Result<PageResult<PodcastListItem>> empty = handler.handle(semantic("  ", null, null, null, null));
        Result<PageResult<PodcastListItem>> unknown = handler.handle(
                new SearchPodcastsQuery(LEARNER, "java", null, null, null, null, "fuzzy"));

        assertThat(empty.getValidationErrors()).extracting(e -> e.field()).containsExactly("keyword");
        assertThat(unknown.getValidationErrors()).extracting(e -> e.field()).containsExactly("mode");
    }
}
