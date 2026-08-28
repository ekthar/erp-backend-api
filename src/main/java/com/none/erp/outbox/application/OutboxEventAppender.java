package com.none.erp.outbox.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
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

    public OutboxEventAppender(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Appends a catalog payload record. The envelope (organization, aggregate,
     * event type/version, occurred-at) is derived from the record itself and the
     * record is serialized as the JSON payload.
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
