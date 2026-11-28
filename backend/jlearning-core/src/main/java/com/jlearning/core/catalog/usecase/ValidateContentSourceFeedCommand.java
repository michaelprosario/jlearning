package com.jlearning.core.catalog.usecase;

/** ADM-01: fetch a feed once, check it matches its type, and return a preview. Nothing is saved. */
public record ValidateContentSourceFeedCommand(String sourceType, String feedLocator, boolean autoDetectType) {
}
