package com.jlearning.core.catalog.usecase;

import java.util.List;

/** ADM-04: the feeds found in an OPML file, classified against the registered sources. */
public record OpmlImportPreview(String documentTitle, List<OpmlImportRow> rows, Counts counts) {

    public OpmlImportPreview {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    public record Counts(int total, int ready, int nameTaken, int alreadyRegistered, int duplicateInFile,
                         int invalid) {

        static Counts of(List<OpmlImportRow> rows) {
            int[] byStatus = new int[OpmlRowStatus.values().length];
            rows.forEach(row -> byStatus[row.status().ordinal()]++);
            return new Counts(rows.size(),
                    byStatus[OpmlRowStatus.READY.ordinal()],
                    byStatus[OpmlRowStatus.NAME_TAKEN.ordinal()],
                    byStatus[OpmlRowStatus.ALREADY_REGISTERED.ordinal()],
                    byStatus[OpmlRowStatus.DUPLICATE_IN_FILE.ordinal()],
                    byStatus[OpmlRowStatus.INVALID.ordinal()]);
        }
    }
}
