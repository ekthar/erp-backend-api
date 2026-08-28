package com.none.erp.pricing.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Emitted when a price list item's price or quantity tier changes. Carries the old
 * and new prices and the full scope so consumers never read back into the pricing
 * module.
 */
public record PriceChangedEvent(
        Long organizationId,
        Long priceItemId,
        Long priceListId,
        Long productId,
        Long productVariantId,
        Long productUnitId,
        Long productBatchId,
        BigDecimal oldPrice,
        BigDecimal newPrice,
        BigDecimal minQty,
        BigDecimal maxQty,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "PRICE_LIST_ITEM";
    public static final String EVENT_TYPE = "PRICE_CHANGED";
    public static final int EVENT_VERSION = 1;

    @Override
    public Long aggregateId() {
        return priceItemId;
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
