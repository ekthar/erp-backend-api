package com.none.erp.adjustment.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Emitted when a stock adjustment is approved and its variances are posted to
 * inventory. Carries the warehouse and per-line variances so consumers never read
 * back into the adjustment module.
 */
public record InventoryAdjustedEvent(
        Long organizationId,
        Long adjustmentId,
        Long storeId,
        Long warehouseId,
        String adjustmentNo,
        String reason,
        List<Line> lines,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "STOCK_ADJUSTMENT";
    public static final String EVENT_TYPE = "INVENTORY_ADJUSTED";
    public static final int EVENT_VERSION = 1;

    /** Per-line variance detail. */
    public record Line(
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal systemQuantity,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            BigDecimal unitCost
    ) {
    }

    @Override
    public Long aggregateId() {
        return adjustmentId;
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
