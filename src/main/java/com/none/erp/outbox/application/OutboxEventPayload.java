package com.none.erp.outbox.application;

import java.time.OffsetDateTime;

/**
 * Marker contract implemented by every domain-event payload record in the catalog.
 * A payload is an immutable {@code record} owned by the module that raises the
 * event; implementing this interface lets {@link OutboxEventAppender} accept the
 * record directly and derive the full outbox envelope from it, so producers do
 * not repeat serialization or column-mapping boilerplate.
 *
 * <p>Implementations must be self-contained: they carry every field a consumer
 * needs (ids, amounts, quantities, before/after values where meaningful) so no
 * consumer ever reads back into the producing module.</p>
 */
public interface OutboxEventPayload {

    /** Owning tenant. Never null. */
    Long organizationId();

    /** Identifier of the aggregate the event is about. */
    Long aggregateId();

    /** Aggregate type label, for example {@code PAYMENT} or {@code STOCK_TRANSFER}. */
    String aggregateType();

    /** Stable event type, for example {@code PAYMENT_CAPTURED}. */
    String eventType();

    /** Schema version of this payload, starting at 1. */
    int eventVersion();

    /** Business time the event occurred. */
    OffsetDateTime occurredAt();
}
