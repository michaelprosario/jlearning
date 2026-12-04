package com.jlearning.core.embedding.usecase;

import java.util.UUID;

/**
 * ADM-06: find the content items closest in meaning to {@code query}.
 *
 * @param limit         1 to 50; null means 10
 * @param sourceId      only this source's items; null for all sources
 * @param includeHidden also return hidden items and items of inactive sources
 */
public record SemanticSearchQuery(String query, Integer limit, UUID sourceId, boolean includeHidden) {
}
