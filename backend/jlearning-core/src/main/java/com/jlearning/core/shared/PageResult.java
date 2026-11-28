package com.jlearning.core.shared;

import java.util.List;
import java.util.function.Function;

/** One page of a list query. {@code page} is zero-based. */
public record PageResult<T>(List<T> items, int page, int pageSize, long totalItems) {

    public PageResult {
        items = List.copyOf(items);
    }

    public int totalPages() {
        return pageSize == 0 ? 0 : (int) ((totalItems + pageSize - 1) / pageSize);
    }

    public <U> PageResult<U> map(Function<T, U> mapper) {
        return new PageResult<>(items.stream().map(mapper).toList(), page, pageSize, totalItems);
    }
}
