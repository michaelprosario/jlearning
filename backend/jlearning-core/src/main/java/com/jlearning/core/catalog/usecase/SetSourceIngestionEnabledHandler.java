package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;

public class SetSourceIngestionEnabledHandler {

    private final ContentSourceModifier modifier;

    public SetSourceIngestionEnabledHandler(ContentSourceRepository sources, Clock clock) {
        this.modifier = new ContentSourceModifier(sources, clock);
    }

    public Result<ContentSourceView> handle(SetSourceIngestionEnabledCommand command) {
        if (command != null && command.enabled() == null) {
            return Result.invalid("enabled", "Choose whether ingestion is enabled.");
        }
        boolean enabled = command != null && command.enabled();
        return modifier.modify(command, (source, now) -> source.setIngestionEnabled(enabled, now),
                enabled ? "Ingestion enabled." : "Ingestion paused.");
    }
}
