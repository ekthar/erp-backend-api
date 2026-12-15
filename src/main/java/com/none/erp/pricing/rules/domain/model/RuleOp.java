package com.none.erp.pricing.rules.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * The operator vocabulary of the pricing rule condition DSL. Numeric attributes
 * are compared as {@link BigDecimal}; string attributes by equality/membership.
 * Ordering operators are only wired up for numeric attributes by {@link RuleDsl}.
 */
public enum RuleOp {

    EQ {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) == 0;
        }
    },
    NEQ {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) != 0;
        }
    },
    IN {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return values.stream().anyMatch(candidate -> compare(actual, candidate) == 0);
        }
    },
    NOTIN {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return values.stream().noneMatch(candidate -> compare(actual, candidate) == 0);
        }
    },
    GT {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) > 0;
        }
    },
    GTE {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) >= 0;
        }
    },
    LT {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) < 0;
        }
    },
    LTE {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            return compare(actual, value) <= 0;
        }
    },
    BETWEEN {
        @Override
        boolean test(Object actual, Object value, List<Object> values) {
            BigDecimal x = (BigDecimal) actual;
            BigDecimal low = (BigDecimal) values.get(0);
            BigDecimal high = (BigDecimal) values.get(1);
            return x.compareTo(low) >= 0 && x.compareTo(high) <= 0;
        }
    };

    abstract boolean test(Object actual, Object value, List<Object> values);

    private static int compare(Object actual, Object expected) {
        if (actual instanceof BigDecimal actualNumber && expected instanceof BigDecimal expectedNumber) {
            return actualNumber.compareTo(expectedNumber);
        }
        return Objects.equals(actual, expected) ? 0 : 1;
    }
}
