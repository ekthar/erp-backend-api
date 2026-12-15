package com.none.erp.report.domain.catalog;

/**
 * A whitelisted dimension: the client-facing logical name mapped to the concrete
 * read-model column and its Java type. Both {@code name} and {@code column} are
 * author-controlled constants declared inside a provider, never client input.
 *
 * @param name       logical field name exposed to clients
 * @param column     concrete read-model column name
 * @param type       Java type used to bind the jOOQ field
 * @param filterable whether this dimension may be used in a filter
 * @param sortable   whether this dimension may be used in a sort
 */
public record DimensionField(String name, String column, Class<?> type, boolean filterable, boolean sortable) {

    public DimensionField {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Dimension name must not be blank");
        }
        if (column == null || column.isBlank()) {
            throw new IllegalArgumentException("Dimension column must not be blank");
        }
        if (type == null) {
            throw new IllegalArgumentException("Dimension type must not be null");
        }
    }

    /** Convenience: filterable and sortable dimension. */
    public static DimensionField of(String name, String column, Class<?> type) {
        return new DimensionField(name, column, type, true, true);
    }
}
