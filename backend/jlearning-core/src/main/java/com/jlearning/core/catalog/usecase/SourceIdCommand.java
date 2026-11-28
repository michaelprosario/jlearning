package com.jlearning.core.catalog.usecase;

import java.util.UUID;

/** Shared shape of commands that target one content source by ID. */
public interface SourceIdCommand {
    UUID id();
}
