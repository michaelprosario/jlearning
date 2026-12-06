package com.jlearning.core.learning.usecase;

/** LRN-03: how a learner's search matches podcasts. */
public enum SearchMode {
    /** Words in the title, description, source name and tags, by relevance then newest. */
    KEYWORD,
    /** Closest in meaning to the query, using content item embeddings (ING-05). */
    SEMANTIC
}
