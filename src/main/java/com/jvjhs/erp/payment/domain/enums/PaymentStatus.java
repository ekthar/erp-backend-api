package com.jvjhs.erp.payment.domain.enums;

public enum PaymentStatus {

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

    /**
     * Check if the status is terminal (no further state changes expected).
     */
    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED || this == REFUNDED;
    }

    /**
     * Check if the payment can accept a refund.
     */
    public boolean isRefundable() {
        return this == COMPLETED || this == PARTIALLY_REFUNDED;
    }
}