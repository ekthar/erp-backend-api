package com.ruledbooks.erp.sale.application.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface SalePaymentPort {
    String paymentMethodType(Long organizationId, Long paymentMethodId);

    PaymentCaptureResult capture(Long organizationId, Long saleId, String currency,
                                 BigDecimal saleTotal, String idempotencyKey,
                                 BigDecimal tenderedAmount, BigDecimal changeAmount,
                                 List<PaymentAllocation> allocations);

    Optional<PaymentCaptureResult> findCapture(Long organizationId, Long saleId, String idempotencyKey);

    PaymentRefundResult refund(Long organizationId, Long saleId, String currency,
                               BigDecimal refundAmount, Long paymentMethodId, String reason,
                               String refundNo);

    record PaymentAllocation(Long paymentMethodId, BigDecimal amount, String referenceNo,
                             String authorizationCode, String status, OffsetDateTime paidAt,
                             Long receivedBy) {}

    record PaymentCaptureResult(boolean successful, String message,
                                BigDecimal tenderedAmount, BigDecimal appliedAmount,
                                BigDecimal changeAmount) {
        public PaymentCaptureResult(boolean successful, String message) {
            this(successful, message, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2),
                    BigDecimal.ZERO.setScale(2));
        }
    }

    record PaymentRefundResult(boolean successful, String message) {}
}
