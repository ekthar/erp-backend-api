package com.none.erp.payment.application.service;

import java.math.BigDecimal;
import java.util.Map;

public interface RazorpayGatewayPort {
    OrderResult createOrder(BigDecimal amount, String currency, String receipt, String idempotencyKey);

    boolean verifyPaymentSignature(String orderId, String paymentId, String signature);

    boolean verifyWebhookSignature(String rawBody, String signature);

    RefundResult createRefund(String paymentId, BigDecimal amount, String receipt);

    record OrderResult(String orderId, BigDecimal amount, String currency, String status) {}

    record RefundResult(String refundId, String paymentId, BigDecimal amount, String status) {}
}
