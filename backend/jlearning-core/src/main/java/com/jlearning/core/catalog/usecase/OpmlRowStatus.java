package com.jlearning.core.catalog.usecase;

/** How one OPML feed compares with the sources already registered (ADM-04). */
public enum OpmlRowStatus {
    /** Looks importable. */
    READY,
    /** The feed is new, but its name clashes with an existing source or an earlier row. */
    NAME_TAKEN,
    /** A source with this feed already exists. */
    ALREADY_REGISTERED,
    /** The same feed appears earlier in the file. */
    DUPLICATE_IN_FILE,
    /** No usable feed URL. */
    INVALID;

    /** Whether the wizard includes the row in the import unless the admin removes it. */
    public boolean includedByDefault() {
        return this == READY || this == NAME_TAKEN;
    }
}
