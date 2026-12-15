package com.none.erp.report.domain;

import java.util.List;

/**
 * A predicate over a whitelisted filterable field. Values are treated as
 * untrusted bind parameters only; the query builder never renders them as SQL
 * text.
 *
 * @param field    whitelisted filterable field name
 * @param operator predicate operator
 * @param values   bind values supplied by the client (arity validated per operator)
 */
public record FilterSpec(String field, FilterOperator operator, List<Object> values) {

    public FilterSpec {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("Filter field must not be blank");
        }
        if (operator == null) {
            throw new IllegalArgumentException("Filter operator must not be null");
        }
        values = values == null ? List.of() : List.copyOf(values);
    }

    public FilterSpec(String field, FilterOperator operator, Object... values) {
        this(field, operator, values == null ? List.of() : List.of(values));
    }
}
