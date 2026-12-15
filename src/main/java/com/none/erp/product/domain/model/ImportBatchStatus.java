package com.none.erp.product.domain.model;

import java.util.Locale;

/**
 * Lifecycle status of a {@code product_import_batches} row: previewed after
 * upload and validation, committed once the import is applied. The name is
 * persisted as-is in the status column.
 */
public enum ImportBatchStatus {

    PREVIEWED,
    COMMITTED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static ImportBatchStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Import batch status code must not be null");
        }
        return ImportBatchStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
