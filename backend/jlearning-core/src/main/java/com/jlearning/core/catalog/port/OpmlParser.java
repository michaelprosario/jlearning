package com.jlearning.core.catalog.port;

import java.util.List;

/**
 * Port that reads an OPML document (ADM-04). Implementations must not resolve DTDs or external
 * entities, and must cap the size and nesting of what they read.
 */
public interface OpmlParser {

    /**
     * Flattens every {@code <outline>} that has an {@code xmlUrl} attribute, depth-first, in document
     * order. Folder outlines (without {@code xmlUrl}) are walked but not returned.
     *
     * @throws OpmlParseException when the text is not well-formed OPML
     */
    OpmlDocument parse(String opml);

    record OpmlDocument(String title, List<OpmlOutline> outlines) {

        public OpmlDocument {
            outlines = outlines == null ? List.of() : List.copyOf(outlines);
        }
    }

    /** Attribute values as written in the file, trimmed; null when absent or blank. */
    record OpmlOutline(String text, String title, String xmlUrl, String htmlUrl, String type, String description) {
    }

    /** The text is not OPML. The message is shown to the admin. */
    class OpmlParseException extends RuntimeException {

        public OpmlParseException(String message) {
            super(message);
        }

        public OpmlParseException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
