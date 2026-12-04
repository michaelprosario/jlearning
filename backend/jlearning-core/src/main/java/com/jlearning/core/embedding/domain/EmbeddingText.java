package com.jlearning.core.embedding.domain;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.shared.Hashes;

import java.util.Objects;

/**
 * The text a content item is embedded from: {@code title + "|" + description}, with the description's
 * HTML already stripped by ingestion (docs/semanticSearch.md §4.2). The hash tells whether an existing
 * embedding was made from the same text. The model's tokenizer truncates long text, so the title,
 * which comes first, is always embedded.
 */
public record EmbeddingText(String text, String hash) {

    public static final String SEPARATOR = "|";

    public EmbeddingText {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(hash, "hash");
    }

    public static EmbeddingText of(ContentItem item) {
        return of(item.getTitle(), item.getDescriptionText());
    }

    public static EmbeddingText of(String title, String descriptionText) {
        String t = title == null ? "" : title.strip();
        String d = descriptionText == null ? "" : descriptionText.strip();
        String text = t + SEPARATOR + d;
        return new EmbeddingText(text, Hashes.sha256Hex(text));
    }
}
