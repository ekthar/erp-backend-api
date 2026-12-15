package com.none.erp.report.domain;

/**
 * Ordering directive. The field must resolve either to a selected dimension, the
 * time bucket, or a measure output alias; the query builder validates this.
 *
 * @param field     dimension field, time field, or measure alias to sort on
 * @param direction sort direction
 */
public record SortSpec(String field, SortDirection direction) {

    public SortSpec {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("Sort field must not be blank");
        }
        if (direction == null) {
            throw new IllegalArgumentException("Sort direction must not be null");
        }
    }
}
