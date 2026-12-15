package com.none.erp.tax.domain.model;

import java.util.Locale;

/**
 * Lifecycle status of an {@code e_invoice_submissions} row. A submission is
 * created {@code PENDING}, atomically claimed into {@code SUBMITTING}, and then
 * settles into one of the provider outcomes. The name is persisted as-is in
 * the status column.
 */
public enum EInvoiceSubmissionStatus {

    PENDING,
    SUBMITTING,
    SUBMITTED,
    FAILED,
    RETRYABLE_FAILURE,
    CANCELLED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static EInvoiceSubmissionStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("E-invoice submission status code must not be null");
        }
        return EInvoiceSubmissionStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
