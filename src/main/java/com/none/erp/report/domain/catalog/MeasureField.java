package com.none.erp.report.domain.catalog;

import com.none.erp.report.domain.Aggregation;

import java.util.Set;

/**
 * A whitelisted measure: logical name, concrete column, type, and the exact set
 * of aggregations permitted on it. Requesting any aggregation outside this set is
 * rejected by the query builder.
 *
 * @param name              logical measure name exposed to clients
 * @param column            concrete read-model column name
 * @param type              Java type used to bind the jOOQ field
 * @param allowedAggregations non-empty set of permitted aggregate functions
 */
public record MeasureField(String name, String column, Class<?> type, Set<Aggregation> allowedAggregations) {

    public MeasureField {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Measure name must not be blank");
        }
        if (column == null || column.isBlank()) {
            throw new IllegalArgumentException("Measure column must not be blank");
        }
        if (type == null) {
            throw new IllegalArgumentException("Measure type must not be null");
        }
        if (allowedAggregations == null || allowedAggregations.isEmpty()) {
            throw new IllegalArgumentException("Measure must allow at least one aggregation");
        }
        allowedAggregations = Set.copyOf(allowedAggregations);
    }

    public boolean allows(Aggregation aggregation) {
        return allowedAggregations.contains(aggregation);
    }
}
