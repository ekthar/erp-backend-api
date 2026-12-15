package com.none.erp.adjustment.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a {@link StockAdjustment}: {@code DRAFT -> APPROVED}.
 * {@link #code()} equals {@code name()} so persisted values stay byte-stable.
 */
public enum AdjustmentStatus implements TransitionableStatus<AdjustmentStatus> {

    DRAFT,
    APPROVED;

    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static AdjustmentStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Stock adjustment status code must not be null");
        }
        return AdjustmentStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(AdjustmentStatus next) {
        return this == DRAFT && next == APPROVED;
    }

    @Override
    public boolean isTerminal() {
        return this == APPROVED;
    }
}
