package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.SourceStatus;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.PageRequest;
import com.jlearning.core.shared.PageResult;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.ValidationError;

import java.util.ArrayList;
import java.util.List;

public class SearchContentSourcesAdminHandler {

    public static final int MAX_KEYWORD_LENGTH = 200;

    private final ContentSourceRepository sources;

    public SearchContentSourcesAdminHandler(ContentSourceRepository sources) {
        this.sources = sources;
    }

    public Result<PageResult<ContentSourceView>> handle(SearchContentSourcesAdminQuery query) {
        SearchContentSourcesAdminQuery q = query == null
                ? new SearchContentSourcesAdminQuery(null, null, null, null, null)
                : query;

        List<ValidationError> errors = new ArrayList<>();
        String keyword = Strings.trimToNull(q.keyword());
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            errors.add(new ValidationError("keyword", "Keyword must be at most " + MAX_KEYWORD_LENGTH + " characters."));
        }
        SourceType type = SourceType.parse(q.sourceType()).orElse(null);
        if (type == null && !Strings.isBlank(q.sourceType())) {
            errors.add(new ValidationError("sourceType", "Unknown source type."));
        }
        SourceStatus status = SourceStatus.parse(q.status()).orElse(null);
        if (status == null && !Strings.isBlank(q.status())) {
            errors.add(new ValidationError("status", "Status must be ACTIVE or INACTIVE."));
        }
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }

        PageResult<ContentSourceView> page = sources
                .search(new ContentSourceRepository.Criteria(keyword, type, status), PageRequest.of(q.page(), q.pageSize()))
                .map(ContentSourceView::from);
        return Result.ok(page);
    }
}
