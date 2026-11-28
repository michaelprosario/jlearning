package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.List;

/** ADM-01: validates the details and the feed, checks uniqueness, and saves a new active source. */
public class AddContentSourceHandler {

    private final ContentSourceRepository sources;
    private final FeedValidator feedValidator;
    private final IdGenerator ids;
    private final Clock clock;

    public AddContentSourceHandler(ContentSourceRepository sources, FeedValidator feedValidator,
                                   IdGenerator ids, Clock clock) {
        this.sources = sources;
        this.feedValidator = feedValidator;
        this.ids = ids;
        this.clock = clock;
    }

    public Result<ContentSourceView> handle(AddContentSourceCommand command) {
        if (command == null) {
            return Result.invalid("name", "Name is required.");
        }
        List<ValidationError> detailErrors = SourceDetailsRules.checkDetails(command.name(), command.description());
        if (!detailErrors.isEmpty()) {
            return Result.invalid(detailErrors);
        }

        Result<ValidatedFeed> feed =
                feedValidator.validate(command.sourceType(), command.feedLocator(), command.autoDetectType());
        if (feed.isFailure()) {
            return feed.castFailure();
        }
        ValidatedFeed validated = feed.getValue();

        List<ValidationError> duplicates = SourceDetailsRules.checkUniqueness(
                sources, command.name(), validated.feedLocator().value(), null);
        if (!duplicates.isEmpty()) {
            return Result.invalid(duplicates);
        }

        boolean ingestionEnabled = command.ingestionEnabled() == null || command.ingestionEnabled();
        ContentSource source = ContentSource.create(ids.newId(), command.name(), command.description(),
                validated.sourceType(), validated.feedLocator(), ingestionEnabled, clock.now());

        Result<ContentSource> saved = SourceDetailsRules.save(() -> sources.save(source));
        return saved.isSuccess()
                ? Result.ok(ContentSourceView.from(saved.getValue()), "Content source added.")
                : saved.castFailure();
    }
}
