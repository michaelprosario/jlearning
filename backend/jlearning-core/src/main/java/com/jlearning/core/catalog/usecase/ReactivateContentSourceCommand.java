package com.jlearning.core.catalog.usecase;

import java.util.UUID;

public record ReactivateContentSourceCommand(UUID id) implements SourceIdCommand {
}
