package com.none.erp.reporting.application.projection;

import java.time.OffsetDateTime;

/**
 * Reporting-LOCAL, minimal input record describing a domain event that a
 * {@link ReadModelProjector} may materialize into a reporting read model.
 *
 * <p>This envelope is intentionally decoupled from any operational module's event
 * classes. It carries only the outbox-row metadata ({@code outboxEventId},
 * {@code organizationId}, {@code eventType}, {@code aggregateType}, {@code aggregateId},
 * {@code occurredAt}) plus a already-parsed, reporting-owned {@code payload} record.
 * Keeping the input reporting-local guarantees it will NOT collide with the fuller
 * EPIC-A/D event catalog once those branches merge: A/D can feed the SAME dispatcher
 * through {@code @TransactionalEventListener(AFTER_COMMIT)} without touching this type.</p>
 *
 * @param outboxEventId  the source {@code outbox_events.id}; drives the cursor so replay is idempotent
 * @param organizationId the owning tenant (from the outbox row); never {@code null}
 * @param eventType      the domain event type (e.g. {@code SALE_COMPLETED})
 * @param aggregateType  the source aggregate type (e.g. {@code SALE})
 * @param aggregateId    the source aggregate id
 * @param occurredAt     when the event occurred (outbox {@code occurred_at})
 * @param payload        the parsed, reporting-owned payload (e.g. {@link SaleCompletedReadModel}); may be {@code null}
 */
public record ReportingEventEnvelope(
        Long outboxEventId,
        Long organizationId,
        String eventType,
        String aggregateType,
        Long aggregateId,
        OffsetDateTime occurredAt,
        Object payload
) {

    /**
     * Returns the payload cast to the requested reporting input record type, or
     * {@code null} when the payload is absent or of a different type. Projectors use
     * this to read their own payload shape without unchecked casts.
     */
    public <T> T payloadAs(Class<T> type) {
        if (payload != null && type.isInstance(payload)) {
            return type.cast(payload);
        }
        return null;
    }
}
