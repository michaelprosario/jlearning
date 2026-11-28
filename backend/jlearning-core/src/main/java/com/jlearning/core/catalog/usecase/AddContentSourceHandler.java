package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.catalog.port.NewSourceIngestion;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.List;

/**
 * ADM-01: validates the details and the feed, checks uniqueness, and saves a new active source.
 * ADM-03: when ingestion is enabled, the source's first ingestion starts straight away, unless the
 * command asks not to (ADM-04 batch import).
 */
public class AddContentSourceHandler {

    private final ContentSourceRepository sources;
    private final FeedValidator feedValidator;
    private final IdGenerator ids;
    private final Clock clock;
    private final NewSourceIngestion firstIngestion;

    public AddContentSourceHandler(ContentSourceRepository sources, FeedValidator feedValidator,
                                   IdGenerator ids, Clock clock, NewSourceIngestion firstIngestion) {
        this.sources = sources;
        this.feedValidator = feedValidator;
        this.ids = ids;
        this.clock = clock;
        this.firstIngestion = firstIngestion == null ? NewSourceIngestion.NONE : firstIngestion;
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
        if (saved.isFailure()) {
            return saved.castFailure();
        }
        ContentSource added = saved.getValue();
        boolean startIngestion = command.startIngestion() == null || command.startIngestion();
        return Result.ok(ContentSourceView.from(added), addedMessage(added, startIngestion));
    }

    private String addedMessage(ContentSource added, boolean startIngestion) {
        if (!added.isIngestionEnabled()) {
            return "Content source added. Ingestion is paused, so nothing is imported until you resume it.";
        }
        if (!startIngestion) {
            return "Content source added. Its content will be imported in the next ingestion run.";
        }
        NewSourceIngestion.Outcome outcome;
        try {
            outcome = firstIngestion.requestFirstIngestion(added.getId());
        } catch (RuntimeException e) {
            outcome = NewSourceIngestion.Outcome.NOT_STARTED;
        }
        return switch (outcome) {
            case STARTED -> "Content source added. Its first ingestion has started.";
            case ALREADY_RUNNING -> "Content source added. Another ingestion run is in progress; "
                    + "use Run now when it finishes, or wait for the next daily run.";
            case NOT_STARTED -> "Content source added. Its content will be imported in the next ingestion run.";
        };
    }
}
