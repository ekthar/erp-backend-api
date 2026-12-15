package com.none.erp.purchasing.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a goods receipt. Receipts are created directly in the
 * {@code RECEIVED} state today; {@link #code()} equals {@code name()} so
 * persisted values stay byte-stable.
 */
public enum GoodsReceiptStatus {

    RECEIVED;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static GoodsReceiptStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Goods receipt status code must not be null");
        }
        return GoodsReceiptStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
