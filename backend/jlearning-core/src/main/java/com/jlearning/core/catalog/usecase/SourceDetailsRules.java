package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.ValidationError;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Name and description rules shared by add and edit. */
final class SourceDetailsRules {

    static final String DUPLICATE_NAME = "A content source with this name already exists.";
    static final String DUPLICATE_LOCATOR = "This feed is already registered as a content source.";

    private SourceDetailsRules() {
    }

    static List<ValidationError> checkDetails(String name, String description) {
        List<ValidationError> errors = new ArrayList<>();
        if (Strings.isBlank(name)) {
            errors.add(new ValidationError("name", "Name is required."));
        } else if (name.trim().length() > ContentSource.MAX_NAME_LENGTH) {
            errors.add(new ValidationError("name", "Name must be at most " + ContentSource.MAX_NAME_LENGTH + " characters."));
        }
        if (description != null && description.trim().length() > ContentSource.MAX_DESCRIPTION_LENGTH) {
            errors.add(new ValidationError("description",
                    "Description must be at most " + ContentSource.MAX_DESCRIPTION_LENGTH + " characters."));
        }
        return errors;
    }

    static List<ValidationError> checkUniqueness(ContentSourceRepository sources, String name,
                                                 String feedLocator, UUID excludeId) {
        List<ValidationError> errors = new ArrayList<>();
        if (sources.existsByNameKey(ContentSource.nameKey(name), excludeId)) {
            errors.add(new ValidationError("name", DUPLICATE_NAME));
        }
        if (sources.existsByFeedLocator(feedLocator, excludeId)) {
            errors.add(new ValidationError(FeedValidator.FIELD_LOCATOR, DUPLICATE_LOCATOR));
        }
        return errors;
    }

    /** Saves, turning a uniqueness race into the same field error the pre-check would have given. */
    static Result<ContentSource> save(Supplier<ContentSource> save) {
        try {
            return Result.ok(save.get());
        } catch (UniqueConstraintViolationException e) {
            return "name".equals(e.getField())
                    ? Result.invalid("name", DUPLICATE_NAME)
                    : Result.invalid(FeedValidator.FIELD_LOCATOR, DUPLICATE_LOCATOR);
        }
    }
}
