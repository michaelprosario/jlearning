package com.jlearning.core.catalog.usecase;

import java.util.UUID;

/**
 * ADM-01: edit any field except the ID. Changing the feed locator or type re-runs feed validation.
 * {@code ingestionEnabled} null leaves the setting unchanged.
 */
public record UpdateContentSourceCommand(UUID id, String name, String description, String sourceType,
                                         String feedLocator, Boolean ingestionEnabled, boolean autoDetectType) {
}
