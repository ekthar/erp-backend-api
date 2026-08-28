package com.none.erp.report.domain;

/**
 * The whitelisted set of predicate operators a report filter may use. The query
 * builder maps each value to a parameterized jOOQ {@code Condition}; client input
 * only supplies bind values, never operator or column identifiers.
 */
public enum FilterOperator {
    EQ(1),
    NEQ(1),
    GT(1),
    GTE(1),
    LT(1),
    LTE(1),
    IN(-1),
    LIKE(1),
    BETWEEN(2),
    DATE_RANGE(2);

    private final int expectedArgs;

    FilterOperator(int expectedArgs) {
        this.expectedArgs = expectedArgs;
    }

    /**
     * Number of values the operator expects. {@code -1} means a variable-length
     * list (one or more), used by {@link #IN}.
     */
    public int expectedArgs() {
        return expectedArgs;
    }

    public boolean isVariableLength() {
        return expectedArgs < 0;
    }

    public String code() {
        return name();
    }

    public static FilterOperator fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Filter operator code must not be null");
        }
        for (FilterOperator value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown filter operator: " + code);
    }
}
