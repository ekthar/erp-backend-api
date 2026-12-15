package com.none.erp.outbox.application;

import com.none.erp.shared.event.DomainEvent;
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
 *
 * <p>Every catalog payload is also a {@link com.none.erp.shared.event.DomainEvent},
 * so the appender can fan the same typed record out in-process to
 * {@code @TransactionalEventListener(AFTER_COMMIT)} handlers (for example the
 * accounting ledger listeners) while the transactional-outbox row serves
 * at-least-once delivery to external consumers.</p>
 */
public interface OutboxEventPayload extends DomainEvent {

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
