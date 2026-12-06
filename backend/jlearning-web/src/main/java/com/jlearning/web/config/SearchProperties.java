package com.jlearning.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Learner search settings (LRN-03).
 *
 * @param semanticEnabled let learners search by meaning (env {@code SEMANTIC_SEARCH_ENABLED}). It also needs
 *                        embeddings turned on ({@code jlearning.embedding.enabled}); off by default
 */
@ConfigurationProperties(prefix = "jlearning.search")
public record SearchProperties(boolean semanticEnabled) {
}
