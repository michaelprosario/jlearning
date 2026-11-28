package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.SourceType;

/**
 * One feed found in an OPML file (ADM-04).
 *
 * @param index        position among the file's feeds, from 0
 * @param feedUrl      the {@code xmlUrl} as written in the file; null when it was blank
 * @param detectedType a YouTube type when the URL is a YouTube feed; null for RSS or Atom, which is
 *                     decided when the feed is fetched at import
 * @param message      why the row is not {@link OpmlRowStatus#READY}; null when it is
 */
public record OpmlImportRow(int index, String name, String description, String feedUrl,
                            SourceType detectedType, OpmlRowStatus status, String message) {
}
