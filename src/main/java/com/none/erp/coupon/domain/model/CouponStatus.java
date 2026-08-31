package com.none.erp.coupon.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a {@link Coupon}. Only {@code ACTIVE} is persisted today
 * (the schema default); {@link #code()} equals {@code name()} so persisted values
 * stay byte-stable.
 */
public enum CouponStatus {

    ACTIVE;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static CouponStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Coupon status code must not be null");
        }
        return CouponStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
