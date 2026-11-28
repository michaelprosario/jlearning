package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.port.Clock;

import java.time.Instant;
import java.util.Optional;
import java.util.function.BiConsumer;

/** Load, change, save for the single-purpose source commands. */
final class ContentSourceModifier {

    private final ContentSourceRepository sources;
    private final Clock clock;

    ContentSourceModifier(ContentSourceRepository sources, Clock clock) {
        this.sources = sources;
        this.clock = clock;
    }

    Result<ContentSourceView> modify(SourceIdCommand command, BiConsumer<ContentSource, Instant> change,
                                     String successMessage) {
        if (command == null || command.id() == null) {
            return Result.invalid("id", "Source ID is required.");
        }
        Optional<ContentSource> found = sources.findById(command.id());
        if (found.isEmpty()) {
            return Result.notFound("Content source not found.");
        }
        ContentSource source = found.get();
        change.accept(source, clock.now());
        try {
            return Result.ok(ContentSourceView.from(sources.save(source)), successMessage);
        } catch (StaleEntityException e) {
            return Result.failure(ErrorType.CONFLICT,
                    "This content source was changed by someone else. Reload it and try again.");
        }
    }
}
