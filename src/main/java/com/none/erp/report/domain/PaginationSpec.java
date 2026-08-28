package com.none.erp.report.domain;

/**
 * Zero-based page request. Caps are enforced by the query builder against the
 * engine configuration, not here, so this record stays a pure value.
 *
 * @param page zero-based page index
 * @param size page size (rows per page)
 */
public record PaginationSpec(int page, int size) {

    public PaginationSpec {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("Page size must be positive");
        }
    }

    public int offset() {
        return page * size;
    }
}
