package com.none.erp.register.domain.model;

import java.util.Locale;

/**
 * Back-office day-close lifecycle for a {@link RegisterSession}, orthogonal to the
 * POS session status ({@link RegisterSessionStatus}):
 *
 * <pre>
 * PENDING_VERIFICATION -> VERIFIED -> CLOSED
 * </pre>
 *
 * A POS-closed session starts at {@code PENDING_VERIFICATION}; a back-office user
 * verifies the counted cash ({@code VERIFIED}) and finally posts the cash variance
 * through the accounting ledger contract, which terminates the day ({@code CLOSED}).
 * Persisted {@link #code()} equals {@code name()}, matching the other status enums
 * in the codebase.
 */
public enum DayCloseStatus {

    PENDING_VERIFICATION,
    VERIFIED,
    CLOSED;

    public String code() {
        return name();
    }

    /**
     * Parses a persisted status code case-insensitively.
     *
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static DayCloseStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Day close status code must not be null");
        }
        return DayCloseStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
