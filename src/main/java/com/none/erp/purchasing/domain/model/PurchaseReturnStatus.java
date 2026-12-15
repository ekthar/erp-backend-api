package com.none.erp.purchasing.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a purchase return. Returns are created directly in the
 * {@code POSTED} state today; {@link #code()} equals {@code name()} so
 * persisted values stay byte-stable.
 */
public enum PurchaseReturnStatus {

    POSTED;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static PurchaseReturnStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Purchase return status code must not be null");
        }
        return PurchaseReturnStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
