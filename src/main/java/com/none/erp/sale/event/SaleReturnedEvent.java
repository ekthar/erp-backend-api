package com.none.erp.sale.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Emitted when a sale return is recorded. Carries the refunded total, currency and
 * per-line quantities/refunds so downstream consumers never read back into the
 * sale module.
 */
public record SaleReturnedEvent(
        Long organizationId,
        Long returnId,
        Long saleId,
        String returnNo,
        String reason,
        String status,
        BigDecimal refundAmount,
        String currency,
        List<Line> lines,
        OffsetDateTime returnedAt,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "SALE_RETURN";
    public static final String EVENT_TYPE = "SALE_RETURNED";
    public static final int EVENT_VERSION = 1;

    /** Per-line return detail. */
    public record Line(
            Long id,
            Long originalSaleLineId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity,
            BigDecimal refundAmount
    ) {
    }

    @Override
    public Long aggregateId() {
        return returnId;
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
