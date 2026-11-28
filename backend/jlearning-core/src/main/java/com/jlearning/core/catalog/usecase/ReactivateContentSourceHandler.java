package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;

/** ADM-01: brings a deactivated source back. Idempotent. */
public class ReactivateContentSourceHandler {

    private final ContentSourceModifier modifier;

    public ReactivateContentSourceHandler(ContentSourceRepository sources, Clock clock) {
        this.modifier = new ContentSourceModifier(sources, clock);
    }

    public Result<ContentSourceView> handle(ReactivateContentSourceCommand command) {
        return modifier.modify(command, ContentSource::reactivate, "Content source reactivated.");
    }
}
