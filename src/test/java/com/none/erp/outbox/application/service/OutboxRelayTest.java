package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OutboxRelayTest {

    private static final Duration CLAIM_TIMEOUT = Duration.ofSeconds(300);

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private StreamOperations<String, Object, Object> streamOperations;

    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        relay = new OutboxRelay(
                outboxEventRepository,
                redisTemplate,
                new OutboxRelayProperties(true, 5000L, 100, 8, 300L, "erp:outbox:events")
        );
        when(redisTemplate.opsForStream()).thenReturn(streamOperations);
        when(streamOperations.add(any(StringRecord.class))).thenReturn(RecordId.autoGenerate());
    }

    @Test
    void publishesClaimedEventsToTheConfiguredStreamAndMarksThemPublished() {
        OutboxEvent event = event(1L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));

        relay.relayPendingEvents();

        verify(streamOperations).add(any(StringRecord.class));
        verify(outboxEventRepository).markPublished(1L);
        verify(outboxEventRepository, never()).markFailed(any(), anyString());
    }

    @Test
    void publishesEventsWithTheFullEventEnvelopeAsStreamFields() {
        OutboxEvent event = event(2L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));

        relay.relayPendingEvents();

        verify(streamOperations).add(argThat(record -> {
            StringRecord stringRecord = (StringRecord) record;
            return "erp:outbox:events".equals(stringRecord.getStream())
                    && "2".equals(stringRecord.getValue().get(OutboxRelay.FIELD_EVENT_ID))
                    && "42".equals(stringRecord.getValue().get(OutboxRelay.FIELD_ORGANIZATION_ID))
                    && "SALE".equals(stringRecord.getValue().get(OutboxRelay.FIELD_AGGREGATE_TYPE))
                    && "90".equals(stringRecord.getValue().get(OutboxRelay.FIELD_AGGREGATE_ID))
                    && "SALE_COMPLETED".equals(stringRecord.getValue().get(OutboxRelay.FIELD_EVENT_TYPE))
                    && "1".equals(stringRecord.getValue().get(OutboxRelay.FIELD_EVENT_VERSION))
                    && stringRecord.getValue().get(OutboxRelay.FIELD_PAYLOAD) != null;
        }));
    }

    @Test
    void keepsEventPendingForRetryWhenAttemptsRemain() {
        OutboxEvent event = event(3L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        when(streamOperations.add(any(StringRecord.class)))
                .thenThrow(new RuntimeException("redis unavailable"));

        relay.relayPendingEvents();

        verify(outboxEventRepository).markFailed(3L, "PENDING");
        verify(outboxEventRepository, never()).markPublished(any());
    }

    @Test
    void marksEventFailedTerminalWhenMaxAttemptsIsReached() {
        OutboxEvent event = event(4L, 7); // next failure is attempt 8 of max 8
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        when(streamOperations.add(any(StringRecord.class)))
                .thenThrow(new RuntimeException("redis unavailable"));

        relay.relayPendingEvents();

        verify(outboxEventRepository).markFailed(4L, "FAILED");
    }

    @Test
    void doesNothingWhenRelayIsDisabled() {
        OutboxRelay disabled = new OutboxRelay(
                outboxEventRepository,
                redisTemplate,
                new OutboxRelayProperties(false, 5000L, 100, 8, 300L, "erp:outbox:events")
        );

        disabled.relayPendingEvents();

        verify(outboxEventRepository, never()).claimPending(anyInt(), anyInt(), any());
        verify(streamOperations, never()).add(any(StringRecord.class));
    }

    @Test
    void containsRepositoryFailuresSoTheSchedulerSurvives() {
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT))
                .thenThrow(new RuntimeException("database down"));

        assertThatCode(() -> relay.relayPendingEvents()).doesNotThrowAnyException();

        verify(streamOperations, never()).add(any(StringRecord.class));
    }

    private OutboxEvent event(Long id, int retryCount) {
        return new OutboxEvent(
                id,
                42L,
                "SALE",
                90L,
                "SALE_COMPLETED",
                1,
                "{\"saleId\":90}",
                OffsetDateTime.parse("2026-08-27T10:00:00Z"),
                "PENDING",
                retryCount,
                null,
                null
        );
    }
}
