package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;

/** ADM-01: hides the source and its podcasts from learners and skips it during ingestion. Idempotent. */
public class DeactivateContentSourceHandler {

    private final ContentSourceModifier modifier;

    public DeactivateContentSourceHandler(ContentSourceRepository sources, Clock clock) {
        this.modifier = new ContentSourceModifier(sources, clock);
    }

    public Result<ContentSourceView> handle(DeactivateContentSourceCommand command) {
        return modifier.modify(command, ContentSource::deactivate, "Content source deactivated.");
    }
}
