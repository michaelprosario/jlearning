package com.jlearning.core.catalog.usecase;

import java.util.UUID;

/** ADM-01: pause or resume importing for one source without hiding its existing content. */
public record SetSourceIngestionEnabledCommand(UUID id, Boolean enabled) implements SourceIdCommand {
}
