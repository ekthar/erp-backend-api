package com.none.erp.sale.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a {@link SaleReturn}. Returns are created directly in the terminal
 * {@code COMPLETED} state today; the enum keeps that single-state model without inventing
 * speculative states. {@link #code()} equals {@code name()} so persisted values are stable.
 */
public enum SaleReturnStatus implements TransitionableStatus<SaleReturnStatus> {

    COMPLETED;

    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static SaleReturnStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Sale return status code must not be null");
        }
        return SaleReturnStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(SaleReturnStatus next) {
        return false;
    }

    @Override
    public boolean isTerminal() {
        return true;
    }
}
