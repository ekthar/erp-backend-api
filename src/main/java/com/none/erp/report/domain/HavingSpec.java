package com.none.erp.report.domain;

import java.math.BigDecimal;

/**
 * Optional post-aggregation threshold applied as a HAVING clause on an aggregated
 * measure. The measure field must be one of the report's selected measures and
 * the aggregation must match; the query builder validates this.
 *
 * @param field       whitelisted measure name the threshold applies to
 * @param aggregation aggregate the threshold applies to (must match a selected measure)
 * @param operator    comparison operator (single-value operators only)
 * @param threshold   comparison value (bind parameter)
 */
public record HavingSpec(String field, Aggregation aggregation, FilterOperator operator, BigDecimal threshold) {

    public HavingSpec {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("Having field must not be blank");
        }
        if (aggregation == null) {
            throw new IllegalArgumentException("Having aggregation must not be null");
        }
        if (operator == null) {
            throw new IllegalArgumentException("Having operator must not be null");
        }
        if (threshold == null) {
            throw new IllegalArgumentException("Having threshold must not be null");
        }
    }
}
