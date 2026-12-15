package com.none.erp.loyalty.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a {@link LoyaltyAccount}. Only {@code ACTIVE} is persisted
 * today (the schema default); {@link #code()} equals {@code name()} so persisted
 * values stay byte-stable.
 */
public enum LoyaltyAccountStatus {

    ACTIVE;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static LoyaltyAccountStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Loyalty account status code must not be null");
        }
        return LoyaltyAccountStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
