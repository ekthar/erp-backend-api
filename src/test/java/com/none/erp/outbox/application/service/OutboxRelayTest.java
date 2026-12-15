package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxBackoffPolicy;
import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OutboxRelayTest {

    private static final Duration CLAIM_TIMEOUT = Duration.ofSeconds(300);
    private static final OutboxRelayProperties PROPERTIES =
            new OutboxRelayProperties(true, 5000L, 100, 8, 300L, "erp:outbox:events", 30L, 2.0, 3600L);

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private OutboxMessagePublisher messagePublisher;

    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        relay = new OutboxRelay(
                outboxEventRepository,
                messagePublisher,
                new OutboxBackoffPolicy(PROPERTIES),
                PROPERTIES
        );
    }

    @Test
    void publishesClaimedEventsAndMarksThemPublished() {
        OutboxEvent event = event(1L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));

        relay.relayPendingEvents();

        verify(messagePublisher).publish(event);
        verify(outboxEventRepository).markPublished(1L);
        verify(outboxEventRepository, never()).markRetry(any(), any(), anyString());
        verify(outboxEventRepository, never()).markDeadLetter(any(), anyString());
    }

    @Test
    void schedulesARetryWithBackoffWhenAttemptsRemain() {
        OutboxEvent event = event(3L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        doThrow(new RuntimeException("redis unavailable")).when(messagePublisher).publish(event);

        OffsetDateTime before = OffsetDateTime.now();
        relay.relayPendingEvents();
        OffsetDateTime after = OffsetDateTime.now();

        ArgumentCaptor<OffsetDateTime> nextAttempt = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
        verify(outboxEventRepository).markRetry(eq(3L), nextAttempt.capture(), error.capture());
        verify(outboxEventRepository, never()).markDeadLetter(any(), anyString());
        verify(outboxEventRepository, never()).markPublished(any());

        // retryCount 0 -> base delay of 30 seconds.
        assertThat(nextAttempt.getValue()).isBetween(before.plusSeconds(30), after.plusSeconds(31));
        assertThat(error.getValue()).contains("redis unavailable");
    }

    @Test
    void appliesExponentialBackoffForLaterRetries() {
        OutboxEvent event = event(5L, 3); // base * 2^3 = 240 seconds
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        doThrow(new RuntimeException("boom")).when(messagePublisher).publish(event);

        OffsetDateTime before = OffsetDateTime.now();
        relay.relayPendingEvents();
        OffsetDateTime after = OffsetDateTime.now();

        ArgumentCaptor<OffsetDateTime> nextAttempt = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(outboxEventRepository).markRetry(eq(5L), nextAttempt.capture(), anyString());
        assertThat(nextAttempt.getValue()).isBetween(before.plusSeconds(240), after.plusSeconds(241));
    }

    @Test
    void movesEventToDeadLetterWhenMaxAttemptsReached() {
        OutboxEvent event = event(4L, 7); // next failure is attempt 8 of max 8
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        doThrow(new RuntimeException("redis unavailable")).when(messagePublisher).publish(event);

        relay.relayPendingEvents();

        ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
        verify(outboxEventRepository).markDeadLetter(eq(4L), error.capture());
        verify(outboxEventRepository, never()).markRetry(any(), any(), anyString());
        assertThat(error.getValue()).contains("redis unavailable");
    }

    @Test
    void completesQuietlyWhenPublishedStatusWriteMatchesNoRows() {
        // A row reclaimed after the claim timeout makes markPublished match zero rows.
        OutboxEvent event = event(6L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        when(outboxEventRepository.markPublished(6L)).thenReturn(0);

        assertThatCode(() -> relay.relayPendingEvents()).doesNotThrowAnyException();

        verify(messagePublisher).publish(event);
        verify(outboxEventRepository).markPublished(6L);
    }

    @Test
    void completesQuietlyWhenRetryStatusWriteMatchesNoRows() {
        OutboxEvent event = event(7L, 0);
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT)).thenReturn(List.of(event));
        doThrow(new RuntimeException("redis unavailable")).when(messagePublisher).publish(event);
        when(outboxEventRepository.markRetry(eq(7L), any(), anyString())).thenReturn(0);

        assertThatCode(() -> relay.relayPendingEvents()).doesNotThrowAnyException();

        verify(outboxEventRepository).markRetry(eq(7L), any(), anyString());
        verify(outboxEventRepository, never()).markDeadLetter(any(), anyString());
    }

    @Test
    void doesNothingWhenRelayIsDisabled() {
        OutboxRelay disabled = new OutboxRelay(
                outboxEventRepository,
                messagePublisher,
                new OutboxBackoffPolicy(PROPERTIES),
                new OutboxRelayProperties(false, 5000L, 100, 8, 300L, "erp:outbox:events", 30L, 2.0, 3600L)
        );

        disabled.relayPendingEvents();

        verify(outboxEventRepository, never()).claimPending(anyInt(), anyInt(), any());
        verify(messagePublisher, never()).publish(any());
    }

    @Test
    void containsRepositoryFailuresSoTheSchedulerSurvives() {
        when(outboxEventRepository.claimPending(100, 8, CLAIM_TIMEOUT))
                .thenThrow(new RuntimeException("database down"));

        assertThatCode(() -> relay.relayPendingEvents()).doesNotThrowAnyException();

        verify(messagePublisher, never()).publish(any());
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
                null,
                null,
                null,
                null
        );
    }
}
