package com.none.erp.sale.domain.model;

import java.util.Locale;

/**
 * Statuses accepted for payment allocations that complete a POS sale.
 * The value is passed through as a string at the DTO/persistence boundary.
 */
public enum PaymentAllocationStatus {

    SUCCESS,
    COMPLETED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static PaymentAllocationStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Payment allocation status code must not be null");
        }
        return PaymentAllocationStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
