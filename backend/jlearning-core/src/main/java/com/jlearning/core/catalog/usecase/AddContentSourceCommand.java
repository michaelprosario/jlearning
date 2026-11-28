package com.jlearning.core.catalog.usecase;

/**
 * ADM-01: register a content source. {@code ingestionEnabled} defaults to true when null.
 * With {@code autoDetectType}, {@code sourceType} may be left empty.
 * {@code startIngestion} (default true when null) asks for the source's first ingestion straight
 * away; the OPML import (ADM-04) turns it off so a batch doesn't contend for the ingestion lock.
 */
public record AddContentSourceCommand(String name, String description, String sourceType, String feedLocator,
                                      Boolean ingestionEnabled, boolean autoDetectType, Boolean startIngestion) {

    public AddContentSourceCommand(String name, String description, String sourceType, String feedLocator,
                                   Boolean ingestionEnabled, boolean autoDetectType) {
        this(name, description, sourceType, feedLocator, ingestionEnabled, autoDetectType, null);
    }
}
