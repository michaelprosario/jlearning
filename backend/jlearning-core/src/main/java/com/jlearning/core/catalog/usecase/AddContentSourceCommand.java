package com.jlearning.core.catalog.usecase;

/**
 * ADM-01: register a content source. {@code ingestionEnabled} defaults to true when null.
 * With {@code autoDetectType}, {@code sourceType} may be left empty.
 */
public record AddContentSourceCommand(String name, String description, String sourceType, String feedLocator,
                                      Boolean ingestionEnabled, boolean autoDetectType) {
}
