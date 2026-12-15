package com.none.erp.register.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a {@link RegisterSession}: {@code OPEN -> CLOSED}. {@link #code()}
 * equals {@code name()} so the session keeps emitting {@code OPEN}/{@code CLOSED} strings
 * at the persistence boundary.
 */
public enum RegisterSessionStatus implements TransitionableStatus<RegisterSessionStatus> {

    OPEN,
    CLOSED;

    @Override
    public String code() {
        return name();
    }

    /**
     * Parses a persisted status code case-insensitively to preserve the previous
     * {@code equalsIgnoreCase} comparison behavior.
     *
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static RegisterSessionStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Register session status code must not be null");
        }
        return RegisterSessionStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(RegisterSessionStatus next) {
        return this == OPEN && next == CLOSED;
    }

    @Override
    public boolean isTerminal() {
        return this == CLOSED;
    }

    /**
     * Whether a session in this state is open for POS activity. Published for cross-module
     * reads (e.g. the sale module validating an active session) so callers never duplicate
     * the raw {@code OPEN} literal.
     */
    public boolean isOpen() {
        return this == OPEN;
    }

    /**
     * Whether the session has already been closed. Published for the register close guard so
     * it can reject a duplicate close on exactly the {@code CLOSED} state (mirroring the prior
     * {@code "CLOSED".equalsIgnoreCase(...)} check) without duplicating the raw literal.
     */
    public boolean isClosed() {
        return this == CLOSED;
    }
}
