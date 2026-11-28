package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.shared.port.Clock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class UpdateContentSourceHandler {

    private final ContentSourceRepository sources;
    private final FeedValidator feedValidator;
    private final Clock clock;

    public UpdateContentSourceHandler(ContentSourceRepository sources, FeedValidator feedValidator, Clock clock) {
        this.sources = sources;
        this.feedValidator = feedValidator;
        this.clock = clock;
    }

    public Result<ContentSourceView> handle(UpdateContentSourceCommand command) {
        if (command == null || command.id() == null) {
            return Result.invalid("id", "Source ID is required.");
        }
        List<ValidationError> detailErrors = SourceDetailsRules.checkDetails(command.name(), command.description());
        if (!detailErrors.isEmpty()) {
            return Result.invalid(detailErrors);
        }
        Optional<ContentSource> found = sources.findById(command.id());
        if (found.isEmpty()) {
            return Result.notFound("Content source not found.");
        }
        ContentSource source = found.get();

        SourceType newType = source.getType();
        FeedLocator newLocator = source.getFeedLocator();
        if (feedChanged(source, command)) {
            Result<ValidatedFeed> feed =
                    feedValidator.validate(command.sourceType(), command.feedLocator(), command.autoDetectType());
            if (feed.isFailure()) {
                return feed.castFailure();
            }
            newType = feed.getValue().sourceType();
            newLocator = feed.getValue().feedLocator();
        }

        List<ValidationError> duplicates = SourceDetailsRules.checkUniqueness(
                sources, command.name(), newLocator.value(), source.getId());
        if (!duplicates.isEmpty()) {
            return Result.invalid(duplicates);
        }

        Instant now = clock.now();
        source.updateDetails(command.name(), command.description(), now);
        source.changeFeed(newType, newLocator, now);
        if (command.ingestionEnabled() != null) {
            source.setIngestionEnabled(command.ingestionEnabled(), now);
        }

        try {
            Result<ContentSource> saved = SourceDetailsRules.save(() -> sources.save(source));
            return saved.isSuccess()
                    ? Result.ok(ContentSourceView.from(saved.getValue()), "Content source updated.")
                    : saved.castFailure();
        } catch (StaleEntityException e) {
            return Result.failure(ErrorType.CONFLICT,
                    "This content source was changed by someone else. Reload it and try again.");
        }
    }

    /** The feed is re-validated when the locator text or the type differs from what is stored. */
    private static boolean feedChanged(ContentSource source, UpdateContentSourceCommand command) {
        if (command.autoDetectType()) {
            return true;
        }
        String locator = Strings.trimToNull(command.feedLocator());
        boolean locatorChanged = locator != null
                && !locator.equals(source.getFeedLocator().value())
                && !locator.equals(source.getFeedLocator().resolvedFeedUrl());
        boolean typeChanged = !Strings.isBlank(command.sourceType())
                && SourceType.parse(command.sourceType()).map(t -> t != source.getType()).orElse(true);
        return locatorChanged || typeChanged || locator == null;
    }
}
