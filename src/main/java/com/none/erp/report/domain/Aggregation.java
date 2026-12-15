package com.none.erp.report.domain;

/**
 * Aggregate functions a report measure may request. Every value carries an
 * explicit SQL code so callers never interpolate raw function names.
 */
public enum Aggregation {
    SUM,
    COUNT,
    AVG,
    MIN,
    MAX;

    /** Stable machine code, kept equal to {@link #name()} per the module enum contract. */
    public String code() {
        return name();
    }

    public static Aggregation fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Aggregation code must not be null");
        }
        for (Aggregation value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown aggregation: " + code);
    }
}
