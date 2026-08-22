package com.ruledbooks.erp.sale.application.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public interface SalePaymentPort {
    String paymentMethodType(Long organizationId, Long paymentMethodId);

    PaymentCaptureResult capture(Long organizationId, Long saleId, String currency,
                                 BigDecimal saleTotal, List<PaymentAllocation> allocations);

    PaymentRefundResult refund(Long organizationId, Long saleId, String currency,
                               BigDecimal refundAmount, Long paymentMethodId, String reason,
                               String idempotencyKey);

    record PaymentAllocation(Long paymentMethodId, BigDecimal amount, String referenceNo,
                             String authorizationCode, String status, OffsetDateTime paidAt,
                             Long receivedBy) {}

    record PaymentCaptureResult(boolean successful, String message,
                                BigDecimal appliedAmount, BigDecimal changeAmount) {
        public PaymentCaptureResult(boolean successful, String message) {
            this(successful, message, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2));
        }
    }

    record PaymentRefundResult(boolean successful, String message) {}
}
