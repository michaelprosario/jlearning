package com.jlearning.core.catalog.usecase;

/** ADM-04: read pasted OPML and list the feeds it contains, without saving or fetching anything. */
public record PreviewOpmlImportCommand(String opml) {
}
