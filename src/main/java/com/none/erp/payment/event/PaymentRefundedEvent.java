package com.none.erp.payment.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Emitted when a refund record is created for a sale/payment. Carries the refunded
 * amount, reason and linkage so consumers never read back into the payment module.
 */
public record PaymentRefundedEvent(
        Long organizationId,
        Long refundId,
        Long saleId,
        Long paymentId,
        String refundNo,
        BigDecimal amount,
        String reason,
        String status,
        OffsetDateTime refundedAt,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "REFUND";
    public static final String EVENT_TYPE = "PAYMENT_REFUNDED";
    public static final int EVENT_VERSION = 1;

    @Override
    public Long aggregateId() {
        return refundId;
    }

    @Override
    public String aggregateType() {
        return AGGREGATE_TYPE;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    @Override
    public int eventVersion() {
        return EVENT_VERSION;
    }
}
