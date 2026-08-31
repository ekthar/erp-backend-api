package com.none.erp.outbox.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import com.none.erp.shared.event.DomainEvent;
import com.none.erp.shared.event.DomainEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OutboxEventAppenderTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private DomainEventPublisher domainEventPublisher;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private record SamplePayload(
            Long organizationId,
            Long aggregateId,
            String aggregateType,
            String eventType,
            int eventVersion,
            OffsetDateTime occurredAt,
            String note
    ) implements OutboxEventPayload {
    }

    @Test
    void serializesPayloadRecordAndAppendsPendingRow() {
        OutboxEventAppender appender =
                new OutboxEventAppender(outboxEventRepository, objectMapper, domainEventPublisher);
        OffsetDateTime occurredAt = OffsetDateTime.parse("2026-08-27T10:00:00Z");
        SamplePayload payload = new SamplePayload(42L, 90L, "SALE", "SALE_DONE", 1, occurredAt, "hello");

        appender.append(payload);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(outboxEventRepository).append(
                eq(42L), eq("SALE"), eq(90L), eq("SALE_DONE"), eq(1), json.capture(), eq(occurredAt));
        assertThat(json.getValue()).contains("\"note\":\"hello\"");
        assertThat(json.getValue()).contains("\"aggregateId\":90");
        // Catalog payload records double as DomainEvents and must be fanned out in-process.
        verify(domainEventPublisher).publish(payload);
    }

    @Test
    void explicitEnvelopeOverloadSerializesArbitraryPayload() {
        OutboxEventAppender appender =
                new OutboxEventAppender(outboxEventRepository, objectMapper, domainEventPublisher);
        OffsetDateTime occurredAt = OffsetDateTime.parse("2026-08-27T10:00:00Z");

        appender.append(1L, "PAYMENT", 5L, "PAYMENT_CAPTURED", 2,
                java.util.Map.of("amount", "10.00"), occurredAt);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(outboxEventRepository).append(
                eq(1L), eq("PAYMENT"), eq(5L), eq("PAYMENT_CAPTURED"), eq(2), json.capture(), eq(occurredAt));
        assertThat(json.getValue()).contains("\"amount\":\"10.00\"");
        // Non-DomainEvent payloads ride the outbox only; nothing is published in-process.
        org.mockito.Mockito.verifyNoInteractions(domainEventPublisher);
    }
}
