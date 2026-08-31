package com.none.erp.tax.domain.model;

import java.util.Locale;

/**
 * Lifecycle status of a {@code tax_documents} row: generated on creation,
 * posted to lock it for e-invoicing, or cancelled. The name is persisted
 * as-is in the status column.
 */
public enum TaxDocumentStatus {

    GENERATED,
    POSTED,
    CANCELLED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static TaxDocumentStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Tax document status code must not be null");
        }
        return TaxDocumentStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
