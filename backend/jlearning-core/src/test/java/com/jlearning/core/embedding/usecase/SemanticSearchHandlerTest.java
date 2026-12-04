package com.jlearning.core.embedding.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.embedding.port.VectorSearch;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.Entries;
import com.jlearning.core.support.FakeEmbeddingProvider;
import com.jlearning.core.support.FakeVectorSearch;
import com.jlearning.core.support.InMemoryContentItemRepository;
import com.jlearning.core.support.InMemoryContentSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SemanticSearchHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-04T02:00:00Z");

    private InMemoryContentItemRepository items;
    private InMemoryContentSourceRepository sources;
    private FakeEmbeddingProvider provider;
    private FakeVectorSearch search;
    private SemanticSearchHandler handler;
    private ContentSource source;

    @BeforeEach
    void setUp() {
        items = new InMemoryContentItemRepository();
        sources = new InMemoryContentSourceRepository();
        provider = new FakeEmbeddingProvider();
        search = new FakeVectorSearch();
        handler = new SemanticSearchHandler(provider, search, items, sources);
        source = sources.save(ContentSource.create(UUID.randomUUID(), "Java Talks", null, SourceType.RSS,
                new FeedLocator("https://example.com/feed", "https://example.com/feed"), true, NOW));
    }

    private ContentItem item(String externalId, String title) {
        return items.save(ContentItem.fromFeedEntry(UUID.randomUUID(), source.getId(),
                Entries.audio(externalId, title), NOW));
    }

    @Test
    void embedsTheQueryAndReturnsItemsInScoreOrder() {
        ContentItem ioc = item("a", "Inversion of control");
        ContentItem di = item("b", "Dependency injection");
        search.matches.add(new VectorSearch.VectorMatch(di.getId(), 0.91));
        search.matches.add(new VectorSearch.VectorMatch(ioc.getId(), 0.84));

        Result<SemanticSearchView> result = handler.handle(
                new SemanticSearchQuery("  dependency injection  ", 5, null, false));

        assertThat(result.isSuccess()).as(result.toString()).isTrue();
        SemanticSearchView view = result.getValue();
        assertThat(provider.queryCalls).containsExactly("dependency injection");
        assertThat(provider.documentCalls).isEmpty();
        assertThat(search.lastModel).isEqualTo(FakeEmbeddingProvider.MODEL);
        assertThat(search.lastLimit).isEqualTo(5);
        assertThat(search.lastFilter).isEqualTo(new VectorSearch.VectorFilter(null, false));
        assertThat(view.model()).isEqualTo(FakeEmbeddingProvider.MODEL);
        assertThat(view.results()).extracting(SemanticSearchView.Match::title)
                .containsExactly("Dependency injection", "Inversion of control");
        assertThat(view.results().get(0).score()).isEqualTo(0.91);
        assertThat(view.results().get(0).sourceName()).isEqualTo("Java Talks");
        assertThat(view.results().get(0).descriptionSnippet()).isEqualTo("About Dependency injection");
    }

    @Test
    void passesTheSourceAndHiddenFiltersAndDefaultsTheLimit() {
        handler.handle(new SemanticSearchQuery("streams", null, source.getId(), true));

        assertThat(search.lastLimit).isEqualTo(SemanticSearchHandler.DEFAULT_LIMIT);
        assertThat(search.lastFilter).isEqualTo(new VectorSearch.VectorFilter(source.getId(), true));
    }

    @Test
    void skipsMatchesWhoseItemNoLongerExists() {
        search.matches.add(new VectorSearch.VectorMatch(UUID.randomUUID(), 0.9));

        assertThat(handler.handle(new SemanticSearchQuery("x", 10, null, false)).getValue().results()).isEmpty();
    }

    @Test
    void validatesTheQueryAndLimit() {
        assertThat(handler.handle(new SemanticSearchQuery("  ", 10, null, false)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("query");
        assertThat(handler.handle(new SemanticSearchQuery("x".repeat(501), 10, null, false)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("query");
        assertThat(handler.handle(new SemanticSearchQuery("x", 0, null, false)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("limit");
        assertThat(handler.handle(new SemanticSearchQuery("x", 51, null, false)).getErrorType())
                .isEqualTo(ErrorType.VALIDATION);
        assertThat(handler.handle(null).getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(provider.queryCalls).isEmpty();
    }

    @Test
    void anUnknownSourceIsNotFound() {
        assertThat(handler.handle(new SemanticSearchQuery("x", 10, UUID.randomUUID(), false)).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
    }

    @Test
    void isUnavailableWhenEmbeddingsAreOff() {
        provider.enabled = false;

        Result<SemanticSearchView> result = handler.handle(new SemanticSearchQuery("x", 10, null, false));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.UNAVAILABLE);
        assertThat(result.getMessages()).containsExactly(ContentEmbedder.DISABLED_MESSAGE);
    }

    @Test
    void isUnavailableWhileTheIndexIsBuildingOrMissing() {
        search.status = VectorSearch.VectorIndexStatus.BUILDING;
        assertThat(handler.handle(new SemanticSearchQuery("x", 10, null, false)).getMessages().get(0))
                .contains("still being built");

        search.status = VectorSearch.VectorIndexStatus.MISSING;
        assertThat(handler.handle(new SemanticSearchQuery("x", 10, null, false)).getErrorType())
                .isEqualTo(ErrorType.UNAVAILABLE);

        search.status = VectorSearch.VectorIndexStatus.NOT_APPLICABLE;
        assertThat(handler.handle(new SemanticSearchQuery("x", 10, null, false)).isSuccess()).isTrue();
    }

    @Test
    void snippetsCutLongDescriptionsAtAWord() {
        String text = ("word ").repeat(100);

        String snippet = SemanticSearchHandler.snippet(text);

        assertThat(snippet).endsWith("word…").hasSizeLessThanOrEqualTo(SemanticSearchHandler.SNIPPET_LENGTH + 1);
        assertThat(SemanticSearchHandler.snippet(" a \n b ")).isEqualTo("a b");
        assertThat(SemanticSearchHandler.snippet(null)).isNull();
    }
}
