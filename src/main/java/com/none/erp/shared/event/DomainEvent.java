package com.none.erp.shared.event;

import java.time.OffsetDateTime;

/**
 * Marker contract for in-process domain events published through {@link DomainEventPublisher}
 * and consumed by {@code @TransactionalEventListener} handlers in the owning module.
 *
 * <p>Events are immutable Java records that carry only the data a downstream module needs, so
 * listeners never have to read back across a module boundary. The accessors below are the generic
 * envelope every domain event shares; concrete events add their own payload fields.</p>
 */
public interface DomainEvent {

    /**
     * @return the tenant the event belongs to; used by listeners to scope their writes.
     */
    Long organizationId();

    /**
     * @return the identifier of the aggregate that emitted the event (e.g. the sale id).
     */
    Long aggregateId();

    /**
     * @return the stable, machine-readable event type (e.g. {@code SALE_COMPLETED}).
     */
    String eventType();

    /**
     * @return when the event occurred, in the publisher's clock.
     */
    OffsetDateTime occurredAt();
}
