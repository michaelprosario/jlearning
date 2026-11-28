package com.jlearning.core.catalog.usecase;

/** ADM-01: list and search all sources, including inactive ones. All filters are optional. */
public record SearchContentSourcesAdminQuery(String keyword, String sourceType, String status,
                                             Integer page, Integer pageSize) {
}
