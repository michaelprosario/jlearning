package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.LEARNER;
import static com.jlearning.core.learning.usecase.LearnerCatalogFixture.NOW;
import static org.assertj.core.api.Assertions.assertThat;

class LearnerContentSourceHandlersTest {

    private LearnerCatalogFixture f;
    private SearchContentSourcesHandler search;
    private GetContentSourceHandler get;
    private ContentSource radio;
    private ContentSource retired;

    @BeforeEach
    void setUp() {
        f = new LearnerCatalogFixture();
        search = new SearchContentSourcesHandler(f.sources);
        get = new GetContentSourceHandler(f.sources);
        f.source("Java Talks");
        radio = f.source("SE Radio");
        radio.updateDetails("SE Radio", "Interviews with software engineers.", NOW);
        radio.recordItemCount(12);
        f.sources.save(radio);
        retired = f.source("Old Feed");
        retired.deactivate(NOW);
        f.sources.save(retired);
    }

    @Test
    void listsOnlyActiveSourcesByName() {
        Result<PageResult<LearnerSourceView>> result =
                search.handle(new SearchContentSourcesQuery(LEARNER, null, null, null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().items()).extracting(LearnerSourceView::name)
                .containsExactly("Java Talks", "SE Radio");
        assertThat(f.sources.lastPage.pageSize()).isEqualTo(20);
    }

    @Test
    void filtersByTrimmedKeyword() {
        Result<PageResult<LearnerSourceView>> result =
                search.handle(new SearchContentSourcesQuery(LEARNER, "  radio ", 0, 10));

        assertThat(result.getValue().items()).extracting(LearnerSourceView::name).containsExactly("SE Radio");
        assertThat(f.sources.lastCriteria.keyword()).isEqualTo("radio");
    }

    @Test
    void emptyListCarriesAFriendlyMessage() {
        Result<PageResult<LearnerSourceView>> result =
                search.handle(new SearchContentSourcesQuery(LEARNER, "nothing like this", null, null));

        assertThat(result.getValue().totalItems()).isZero();
        assertThat(result.getMessages()).containsExactly(SearchContentSourcesHandler.EMPTY);
    }

    @Test
    void overlongKeywordIsInvalid() {
        Result<PageResult<LearnerSourceView>> result = search.handle(new SearchContentSourcesQuery(
                LEARNER, "x".repeat(SearchContentSourcesHandler.MAX_KEYWORD_LENGTH + 1), null, null));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
    }

    @Test
    void requiresASignedInLearner() {
        assertThat(search.handle(new SearchContentSourcesQuery(null, null, null, null)).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(get.handle(new GetContentSourceQuery(null, radio.getId())).getErrorType())
                .isEqualTo(ErrorType.UNAUTHORIZED);
    }

    @Test
    void showsNameDescriptionTypeAndItemCount() {
        Result<LearnerSourceView> result = get.handle(new GetContentSourceQuery(LEARNER, radio.getId()));

        assertThat(result.isSuccess()).isTrue();
        LearnerSourceView v = result.getValue();
        assertThat(v.id()).isEqualTo(radio.getId());
        assertThat(v.name()).isEqualTo("SE Radio");
        assertThat(v.description()).isEqualTo("Interviews with software engineers.");
        assertThat(v.sourceType()).isEqualTo(SourceType.RSS);
        assertThat(v.itemCount()).isEqualTo(12);
    }

    @Test
    void inactiveAndUnknownSourcesAreNotFound() {
        assertThat(get.handle(new GetContentSourceQuery(LEARNER, retired.getId())).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
        assertThat(get.handle(new GetContentSourceQuery(LEARNER, UUID.randomUUID())).getErrorType())
                .isEqualTo(ErrorType.NOT_FOUND);
    }

    @Test
    void missingSourceIdIsInvalid() {
        assertThat(get.handle(new GetContentSourceQuery(LEARNER, null)).getValidationErrors())
                .extracting(e -> e.field()).containsExactly("sourceId");
    }
}
