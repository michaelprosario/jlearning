package com.jlearning.core.learning.usecase;

import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;

/** As a learner, I can explore the list of content sources. Only active sources are listed. */
public class SearchContentSourcesHandler {

    public static final int MAX_KEYWORD_LENGTH = 200;
    static final String EMPTY = "No content sources found.";

    private final ContentSourceRepository sources;

    public SearchContentSourcesHandler(ContentSourceRepository sources) {
        this.sources = sources;
    }

    public Result<PageResult<LearnerSourceView>> handle(SearchContentSourcesQuery query) {
        if (query == null || query.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        String keyword = Strings.trimToNull(query.keyword());
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            return Result.invalid("keyword", "Keyword must be at most " + MAX_KEYWORD_LENGTH + " characters.");
        }
        PageResult<LearnerSourceView> page = sources
                .search(new ContentSourceRepository.Criteria(keyword, null, SourceStatus.ACTIVE),
                        PageRequest.of(query.page(), query.pageSize()))
                .map(LearnerSourceView::from);
        return page.totalItems() == 0 ? Result.ok(page, EMPTY) : Result.ok(page);
    }
}
