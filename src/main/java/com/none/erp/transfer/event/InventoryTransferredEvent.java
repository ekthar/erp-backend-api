package com.none.erp.transfer.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Emitted when a stock transfer is received and goods land in the destination
 * warehouse. Carries source/destination warehouses and per-line quantities so
 * consumers never read back into the transfer module.
 */
public record InventoryTransferredEvent(
        Long organizationId,
        Long transferId,
        Long fromStoreId,
        Long toStoreId,
        Long fromWarehouseId,
        Long toWarehouseId,
        String transferNo,
        List<Line> lines,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "STOCK_TRANSFER";
    public static final String EVENT_TYPE = "INVENTORY_TRANSFERRED";
    public static final int EVENT_VERSION = 1;

    /** Per-line transferred quantity. */
    public record Line(
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity
    ) {
    }

    @Override
    public Long aggregateId() {
        return transferId;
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
