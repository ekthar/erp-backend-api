package com.none.erp.product.domain.model;

import java.util.Locale;

/**
 * Validation outcome of a product import row, persisted to
 * {@code product_import_rows.status}.
 */
public enum ImportRowStatus {

    IMPORTABLE,
    IMPORTABLE_WITH_WARNING,
    REJECTED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static ImportRowStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Import row status code must not be null");
        }
        return ImportRowStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
