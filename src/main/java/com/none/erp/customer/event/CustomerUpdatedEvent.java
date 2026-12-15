package com.none.erp.customer.event;

import com.none.erp.outbox.application.OutboxEventPayload;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Emitted when a customer's master data changes. Carries the post-update snapshot
 * a consumer needs (identity, contact, group, credit terms and active flag) so no
 * consumer reads back into the customer module.
 */
public record CustomerUpdatedEvent(
        Long organizationId,
        Long customerId,
        String code,
        String legalName,
        String displayName,
        String taxNumber,
        String phone,
        String email,
        Long customerGroupId,
        BigDecimal creditLimit,
        Integer creditDays,
        boolean active,
        long version,
        OffsetDateTime occurredAt
) implements OutboxEventPayload {

    public static final String AGGREGATE_TYPE = "CUSTOMER";
    public static final String EVENT_TYPE = "CUSTOMER_UPDATED";
    public static final int EVENT_VERSION = 1;

    @Override
    public Long aggregateId() {
        return customerId;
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
