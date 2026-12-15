package com.none.erp.payment.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Emitted when a payment record is created against a sale. Carries the captured
 * amount, method and reference so downstream consumers (for example accounting or
 * reconciliation) never read back into the payment module.
 */
public record PaymentCapturedEvent(
        Long organizationId,
        Long paymentId,
        Long saleId,
        Long paymentMethodId,
        BigDecimal amount,
        String currency,
        String referenceNo,
        String status,
        OffsetDateTime paidAt,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "PAYMENT";
    public static final String EVENT_TYPE = "PAYMENT_CAPTURED";
    public static final int EVENT_VERSION = 1;

    @Override
    public Long aggregateId() {
        return paymentId;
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
