package com.none.erp.report.domain;

/**
 * A group-by dimension referencing a whitelisted dimension field.
 *
 * @param field whitelisted dimension name (never a raw column identifier)
 */
public record DimensionSpec(String field) {

    public DimensionSpec {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("Dimension field must not be blank");
        }
    }
}
