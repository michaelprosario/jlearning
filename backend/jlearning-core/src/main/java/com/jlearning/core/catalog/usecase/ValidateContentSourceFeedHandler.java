package com.jlearning.core.catalog.usecase;

import com.jlearning.core.shared.Result;

public class ValidateContentSourceFeedHandler {

    private final FeedValidator feedValidator;

    public ValidateContentSourceFeedHandler(FeedValidator feedValidator) {
        this.feedValidator = feedValidator;
    }

    public Result<ValidatedFeed> handle(ValidateContentSourceFeedCommand command) {
        if (command == null) {
            return Result.invalid("feedLocator", "Feed locator is required.");
        }
        Result<ValidatedFeed> result =
                feedValidator.validate(command.sourceType(), command.feedLocator(), command.autoDetectType());
        return result.isSuccess() ? Result.ok(result.getValue(), "Feed is valid.") : result;
    }
}
