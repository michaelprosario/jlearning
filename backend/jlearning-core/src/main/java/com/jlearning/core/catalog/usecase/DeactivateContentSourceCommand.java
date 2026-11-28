package com.jlearning.core.catalog.usecase;

import java.util.UUID;

/** ADM-01: soft delete. Bookmarks and subscriptions are kept in case the source comes back. */
public record DeactivateContentSourceCommand(UUID id) implements SourceIdCommand {
}
