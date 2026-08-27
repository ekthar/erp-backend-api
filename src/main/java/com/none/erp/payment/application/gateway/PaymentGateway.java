package com.none.erp.payment.application.gateway;

import java.math.BigDecimal;

/**
 * Provider-neutral payment gateway contract. Implementations integrate an
 * external payment provider (e.g. Razorpay). Money is passed in minor units
 * (paise for INR) because gateways reject decimal amounts.
 *
 * <p>Order and refund identifiers are persisted as {@code payment_transactions}
 * log rows, keeping this seam free of persistence concerns.</p>
 */
public interface PaymentGateway {

    /** Stable provider code stored on transaction logs (e.g. {@code RAZORPAY}). */
    String providerCode();

    /**
     * Creates a gateway order for a pending payment session. The receipt
     * correlates the gateway order back to the ERP payment id.
     */
    GatewayOrder createOrder(GatewayOrderRequest request);

    /** Initiates a refund against a previously captured gateway payment. */
    GatewayRefund createRefund(GatewayRefundRequest request);

    record GatewayOrderRequest(
            String receipt,
            long amountMinor,
            String currency,
            Long paymentId,
            Long organizationId
    ) {}

    record GatewayOrder(String gatewayOrderId, String currency, long amountMinor) {}

    record GatewayRefundRequest(String gatewayPaymentId, long amountMinor, String reason) {}

    record GatewayRefund(String gatewayRefundId, String status) {}

    static long toMinorUnits(BigDecimal amount) {
        try {
            return amount.movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Payment amount has sub-paise precision: " + amount);
        }
    }
}