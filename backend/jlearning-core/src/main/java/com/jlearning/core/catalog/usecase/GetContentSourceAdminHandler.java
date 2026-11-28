package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;

public class GetContentSourceAdminHandler {

    private final ContentSourceRepository sources;

    public GetContentSourceAdminHandler(ContentSourceRepository sources) {
        this.sources = sources;
    }

    public Result<ContentSourceView> handle(GetContentSourceAdminQuery query) {
        if (query == null || query.id() == null) {
            return Result.invalid("id", "Source ID is required.");
        }
        return sources.findById(query.id())
                .map(s -> Result.ok(ContentSourceView.from(s)))
                .orElseGet(() -> Result.notFound("Content source not found."));
    }
}
