package com.none.erp.product.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.time.OffsetDateTime;

/**
 * Emitted when a product's master data changes. Carries the post-update snapshot a
 * consumer needs (identity, classification, tracking flags, active state) so no
 * consumer reads back into the product module.
 */
public record ProductUpdatedEvent(
        Long organizationId,
        Long productId,
        String sku,
        String name,
        String description,
        Long categoryId,
        Long brandId,
        String productType,
        boolean trackBatch,
        boolean trackSerial,
        boolean trackExpiry,
        boolean active,
        long version,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "PRODUCT";
    public static final String EVENT_TYPE = "PRODUCT_UPDATED";
    public static final int EVENT_VERSION = 1;

    @Override
    public Long aggregateId() {
        return productId;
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
