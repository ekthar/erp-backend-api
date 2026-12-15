package com.none.erp.purchasing.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Emitted when goods are received against an approved purchase order. Carries the
 * supplier, order and per-line received quantities/costs so consumers never read
 * back into the purchasing module.
 */
public record PurchaseReceivedEvent(
        Long organizationId,
        Long receiptId,
        Long purchaseOrderId,
        Long storeId,
        Long supplierId,
        Long warehouseId,
        boolean overReceipt,
        List<Line> lines,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "PURCHASE_RECEIPT";
    public static final String EVENT_TYPE = "PURCHASE_RECEIVED";
    public static final int EVENT_VERSION = 1;

    /** Per-line received quantity and unit cost. */
    public record Line(
            Long productId,
            Long productUnitId,
            Long batchId,
            BigDecimal quantity,
            BigDecimal unitCost
    ) {
    }

    @Override
    public Long aggregateId() {
        return receiptId;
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
