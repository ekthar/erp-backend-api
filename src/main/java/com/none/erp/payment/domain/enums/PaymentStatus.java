package com.none.erp.payment.domain.enums;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum PaymentStatus implements TransitionableStatus<PaymentStatus> {

    /**
     * Initial state when a payment intent/invoice is generated but money has not been received yet.
     */
    PENDING,

    /**
     * Payment is temporarily held for processing, verification, or manual review (e.g., bank clearance).
     */
    PROCESSING,

    /**
     * Payment successfully received, cleared, and settled.
     */
    COMPLETED,

    /**
     * Payment transaction failed due to insufficient funds, declined card, gateway error, etc.
     */
    FAILED,

    /**
     * Payment was explicitly cancelled by the user, merchant, or system before completion.
     */
    CANCELLED,

    /**
     * Payment was partially refunded to the customer.
     */
    PARTIALLY_REFUNDED,

    /**
     * Payment was fully refunded to the customer.
     */
    REFUNDED;

    private static final Set<PaymentStatus> FROM_PENDING = EnumSet.of(PROCESSING, COMPLETED, FAILED, CANCELLED);
    private static final Set<PaymentStatus> FROM_PROCESSING = EnumSet.of(COMPLETED, FAILED, CANCELLED);
    private static final Set<PaymentStatus> FROM_COMPLETED = EnumSet.of(PARTIALLY_REFUNDED, REFUNDED);
    private static final Set<PaymentStatus> FROM_PARTIALLY_REFUNDED = EnumSet.of(REFUNDED);

    @Override
    public String code() {
        return name();
    }

    /**
     * Check if the status is terminal (no further state changes expected).
     */
    @Override
    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED || this == REFUNDED;
    }

    @Override
    public boolean canTransitionTo(PaymentStatus next) {
        if (next == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> FROM_PENDING.contains(next);
            case PROCESSING -> FROM_PROCESSING.contains(next);
            case COMPLETED -> FROM_COMPLETED.contains(next);
            case PARTIALLY_REFUNDED -> FROM_PARTIALLY_REFUNDED.contains(next);
            case FAILED, CANCELLED, REFUNDED -> false;
        };
    }

    /**
     * Whether money has actually been captured for this payment (as opposed to intent-only
     * states). Only captured-class payments may emit {@code PaymentCapturedEvent} so
     * downstream accounting never posts money that has not moved.
     */
    public boolean isCaptured() {
        return this == COMPLETED || this == PARTIALLY_REFUNDED || this == REFUNDED;
    }

    /**
     * Check if the payment can accept a refund.
     */
    public boolean isRefundable() {
        return this == COMPLETED || this == PARTIALLY_REFUNDED;
    }

    /**
     * Parses a persisted status code into the enum, case-insensitively.
     *
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static PaymentStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Payment status code must not be null");
        }
        return PaymentStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
