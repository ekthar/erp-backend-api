package com.none.erp.report.domain;

/**
 * A requested measure: the whitelisted measure field name plus the aggregate to
 * apply. The optional {@code alias} names the output column; when null the query
 * builder derives a deterministic alias.
 *
 * @param field       whitelisted measure name (never a raw column identifier)
 * @param aggregation aggregate function to apply
 * @param alias       optional output alias
 */
public record MeasureSpec(String field, Aggregation aggregation, String alias) {

    public MeasureSpec {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("Measure field must not be blank");
        }
        if (aggregation == null) {
            throw new IllegalArgumentException("Measure aggregation must not be null");
        }
    }

    public MeasureSpec(String field, Aggregation aggregation) {
        this(field, aggregation, null);
    }

    /** Deterministic output alias, e.g. {@code sum_net_amount}. */
    public String resolvedAlias() {
        if (alias != null && !alias.isBlank()) {
            return alias;
        }
        return (aggregation.code() + "_" + field).toLowerCase();
    }
}
