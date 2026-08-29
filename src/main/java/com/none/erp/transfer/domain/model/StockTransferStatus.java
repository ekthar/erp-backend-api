package com.none.erp.transfer.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a {@link StockTransfer}: {@code DRAFT -> SHIPPED -> RECEIVED}.
 * {@link #code()} equals {@code name()} so the repository UPDATE ... WHERE status = '...'
 * predicates keep emitting the identical string codes.
 */
public enum StockTransferStatus implements TransitionableStatus<StockTransferStatus> {

    DRAFT,
    SHIPPED,
    RECEIVED;

    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static StockTransferStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Stock transfer status code must not be null");
        }
        return StockTransferStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(StockTransferStatus next) {
        return switch (this) {
            case DRAFT -> next == SHIPPED;
            case SHIPPED -> next == RECEIVED;
            case RECEIVED -> false;
        };
    }

    @Override
    public boolean isTerminal() {
        return this == RECEIVED;
    }
}
