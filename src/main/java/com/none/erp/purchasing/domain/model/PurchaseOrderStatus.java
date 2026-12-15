package com.none.erp.purchasing.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a {@link PurchaseOrder} header. Only {@code DRAFT -> APPROVED}
 * exists in the system today; {@code APPROVED} is the working terminal state for the
 * header (receipts and invoices are separate documents). {@link #code()} equals
 * {@code name()} so persisted values are unchanged.
 */
public enum PurchaseOrderStatus implements TransitionableStatus<PurchaseOrderStatus> {

    DRAFT,
    APPROVED;

    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static PurchaseOrderStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Purchase order status code must not be null");
        }
        return PurchaseOrderStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(PurchaseOrderStatus next) {
        return this == DRAFT && next == APPROVED;
    }

    @Override
    public boolean isTerminal() {
        return this == APPROVED;
    }
}
