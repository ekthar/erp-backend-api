package com.none.erp.communication.job;

import com.none.erp.communication.application.service.CommunicationAuditRecorder;
import com.none.erp.communication.application.service.CommunicationOutboxClaimService;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalEmailPort;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommunicationDeliveryJobTest {
    @Mock private CommunicationOutboxRepository outboxRepository;
    @Mock private ObjectProvider<TransactionalEmailPort> emailPortProvider;
    @Mock private TransactionalEmailPort emailPort;
    @Mock private CommunicationAuditRecorder auditRecorder;

    private final SesEmailProperties properties = new SesEmailProperties();
    private CommunicationDeliveryJob job;

    @BeforeEach
    void setUp() {
        job = new CommunicationDeliveryJob(outboxRepository,
                new CommunicationOutboxClaimService(outboxRepository),
                emailPortProvider, properties, auditRecorder);
    }

    @Test
    void doesNothingWhileSesDeliveryIsDisabled() {
        when(emailPortProvider.getIfAvailable()).thenReturn(null);

        job.deliverDueMessages();

        verifyNoInteractions(outboxRepository);
    }

    @Test
    void doesNothingWhenWorkerSwitchIsOff() {
        when(emailPortProvider.getIfAvailable()).thenReturn(emailPort);
        properties.setWorkerEnabled(false);

        job.deliverDueMessages();

        verifyNoInteractions(outboxRepository);
    }

    @Test
    void claimsOnlyEmailChannelMessages() {
        when(emailPortProvider.getIfAvailable()).thenReturn(emailPort);
        properties.setWorkerEnabled(true);
        when(outboxRepository.claimDue(eq(Channel.EMAIL), anyInt(), any(), any())).thenReturn(List.of());

        job.deliverDueMessages();

        verify(outboxRepository).claimDue(eq(Channel.EMAIL), eq(50), any(), any());
    }

    @Test
    void marksSentAndFailuresAccordingToProviderResult() {
        when(emailPortProvider.getIfAvailable()).thenReturn(emailPort);
        properties.setWorkerEnabled(true);
        var delivered = message(1L);
        var throttled = message(2L);
        when(outboxRepository.claimDue(eq(Channel.EMAIL), anyInt(), any(), any()))
                .thenReturn(List.of(delivered, throttled));
        when(emailPort.send(any())).thenReturn(
                DeliveryResult.accepted("ses-1"),
                DeliveryResult.retryableFailure("THROTTLING", "slow down"));

        job.deliverDueMessages();

        verify(outboxRepository).markSent(eq(1L), eq("ses-1"), any());
        verify(outboxRepository).markFailure(eq(2L), eq(true), eq("THROTTLING"), eq("slow down"),
                any(), eq(properties.getMaxAttempts()), any());
        verify(outboxRepository, never()).markFailure(eq(1L), anyBoolean(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void auditsSentMessagesAndTerminalFailures() {
        when(emailPortProvider.getIfAvailable()).thenReturn(emailPort);
        properties.setWorkerEnabled(true);
        var delivered = message(1L);
        var dead = message(2L);
        when(outboxRepository.claimDue(eq(Channel.EMAIL), anyInt(), any(), any()))
                .thenReturn(List.of(delivered, dead));
        when(emailPort.send(any())).thenReturn(
                DeliveryResult.accepted("ses-1"),
                DeliveryResult.permanentFailure("INVALID_EMAIL", "bad address"));
        when(outboxRepository.markFailure(eq(2L), eq(false), eq("INVALID_EMAIL"), eq("bad address"),
                isNull(), eq(properties.getMaxAttempts()), any()))
                .thenReturn(DeliveryStatus.PERMANENT_FAILURE);

        job.deliverDueMessages();

        verify(auditRecorder).recordSent(eq(delivered), eq("ses-1"), any());
        verify(auditRecorder).recordPermanentFailure(eq(dead), eq("INVALID_EMAIL"), eq("bad address"), any());
    }

    @Test
    void doesNotAuditRetryableFailures() {
        when(emailPortProvider.getIfAvailable()).thenReturn(emailPort);
        properties.setWorkerEnabled(true);
        var throttled = message(3L);
        when(outboxRepository.claimDue(eq(Channel.EMAIL), anyInt(), any(), any()))
                .thenReturn(List.of(throttled));
        when(emailPort.send(any())).thenReturn(DeliveryResult.retryableFailure("THROTTLING", "slow down"));
        when(outboxRepository.markFailure(eq(3L), eq(true), eq("THROTTLING"), eq("slow down"),
                any(), eq(properties.getMaxAttempts()), any()))
                .thenReturn(DeliveryStatus.RETRYABLE_FAILURE);

        job.deliverDueMessages();

        verify(auditRecorder, never()).recordSent(any(), any(), any());
        verify(auditRecorder, never()).recordPermanentFailure(any(), any(), any(), any());
    }

    @Test
    void purgesTerminalRowsOlderThanRetentionWindow() {
        properties.setRetentionHours(24);

        job.purgeExpiredMessages();

        verify(outboxRepository).purgeTerminalBefore(any());
    }

    @Test
    void skipsPurgeWhenRetentionIsDisabled() {
        properties.setRetentionHours(0);

        job.purgeExpiredMessages();

        verifyNoInteractions(outboxRepository);
    }

    private CommunicationOutboxMessage message(long id) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new CommunicationOutboxMessage(id, 42L, Channel.EMAIL,
                com.none.erp.communication.domain.model.CommunicationModels.NotificationType.PASSWORD_RESET_REQUESTED,
                "user@example.com", "Subject", "Text", null, "dedupe", null,
                com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus.SENDING,
                0, now, now, null, null, null, now, now);
    }
}
