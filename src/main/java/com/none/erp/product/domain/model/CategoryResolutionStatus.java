package com.none.erp.product.domain.model;

import java.util.Locale;

/**
 * Category-resolution outcome of a product import row, persisted to
 * {@code product_import_rows.category_status}.
 */
public enum CategoryResolutionStatus {

    ASSIGNED,
    MISSING,
    AMBIGUOUS,
    INVALID_PARENT,
    INACTIVE,
    NOT_FOUND;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static CategoryResolutionStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Category resolution status code must not be null");
        }
        return CategoryResolutionStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
