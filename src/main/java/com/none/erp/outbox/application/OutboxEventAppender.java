package com.none.erp.outbox.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import com.none.erp.shared.event.DomainEvent;
import com.none.erp.shared.event.DomainEventPublisher;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * The single reusable seam producers use to emit domain events into the
 * transactional outbox. It serializes the payload to JSON with the shared
 * {@link ObjectMapper} and inserts a {@code PENDING} row in the caller's
 * transaction, so producers never duplicate serialization or column mapping.
 *
 * <p>Producers should prefer {@link #append(OutboxEventPayload)}, passing an
 * immutable payload record that implements {@link OutboxEventPayload}. The
 * explicit-field overload exists for callers that assemble the envelope manually.</p>
 */
@Component
public class OutboxEventAppender {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher domainEventPublisher;

    public OutboxEventAppender(
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            DomainEventPublisher domainEventPublisher) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.domainEventPublisher = domainEventPublisher;
    }

    /**
     * Appends a catalog payload record. The envelope (organization, aggregate,
     * event type/version, occurred-at) is derived from the record itself and the
     * record is serialized as the JSON payload.
     *
     * <p>The same typed record is also published in-process via
     * {@link DomainEventPublisher}, so {@code AFTER_COMMIT} listeners (accounting
     * ledger posting, etc.) react once the caller's transaction commits, while the
     * outbox row remains the at-least-once channel for external consumers.
     * In-process handlers must be idempotent — the ledger posting engine already
     * deduplicates on {@code (organizationId, sourceType, sourceId)}.</p>
     */
    public void append(OutboxEventPayload payload) {
        append(
                payload.organizationId(),
                payload.aggregateType(),
                payload.aggregateId(),
                payload.eventType(),
                payload.eventVersion(),
                payload,
                payload.occurredAt()
        );
    }

    /**
     * Appends an event with an explicitly supplied envelope, serializing
     * {@code payload} to JSON. Inserts a {@code PENDING} row in the caller's
     * transaction.
     */
    public void append(
            Long organizationId,
            String aggregateType,
            Long aggregateId,
            String eventType,
            int eventVersion,
            Object payload,
            OffsetDateTime occurredAt
    ) {
        String json = serialize(payload);
        outboxEventRepository.append(
                organizationId,
                aggregateType,
                aggregateId,
                eventType,
                eventVersion,
                json,
                occurredAt
        );
        // Fan out in-process to @TransactionalEventListener(AFTER_COMMIT) handlers.
        // Only catalog payload records qualify; the AFTER_COMMIT phase guarantees
        // listeners never observe uncommitted state or a rolled-back transaction.
        if (payload instanceof DomainEvent domainEvent) {
            domainEventPublisher.publish(domainEvent);
        }
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Failed to serialize outbox event payload of type "
                            + (payload == null ? "null" : payload.getClass().getName()),
                    exception
            );
        }
    }
}
