package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationDeliveryAuditEntry;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationAuditRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CommunicationAuditRecorderTest {

    @Test
    void recordSentCapturesRecipientAndProviderReference() {
        CommunicationAuditRepository repository = mock(CommunicationAuditRepository.class);
        CommunicationAuditRecorder recorder = new CommunicationAuditRecorder(repository);
        OffsetDateTime sentAt = OffsetDateTime.now(ZoneOffset.UTC);

        recorder.recordSent(message(9L), "provider-9", sentAt);

        ArgumentCaptor<CommunicationDeliveryAuditEntry> captured =
                ArgumentCaptor.forClass(CommunicationDeliveryAuditEntry.class);
        verify(repository).record(captured.capture());
        var entry = captured.getValue();
        assertThat(entry.status()).isEqualTo(DeliveryStatus.SENT);
        assertThat(entry.providerMessageId()).isEqualTo("provider-9");
        assertThat(entry.errorCode()).isNull();
        assertThat(entry.recipient()).isEqualTo("+919876543210");
        assertThat(entry.channel()).isEqualTo(Channel.SMS);
        assertThat(entry.notificationType()).isEqualTo(NotificationType.LOGIN_SECURITY_ALERT);
        assertThat(entry.organizationId()).isEqualTo(42L);
        assertThat(entry.outboxId()).isEqualTo(9L);
        assertThat(entry.occurredAt()).isEqualTo(sentAt);
    }

    @Test
    void recordPermanentFailureCapturesErrorDetails() {
        CommunicationAuditRepository repository = mock(CommunicationAuditRepository.class);
        CommunicationAuditRecorder recorder = new CommunicationAuditRecorder(repository);
        OffsetDateTime failedAt = OffsetDateTime.now(ZoneOffset.UTC);

        recorder.recordPermanentFailure(message(9L), "BLOCKED", "recipient blocked the sender", failedAt);

        ArgumentCaptor<CommunicationDeliveryAuditEntry> captured =
                ArgumentCaptor.forClass(CommunicationDeliveryAuditEntry.class);
        verify(repository).record(captured.capture());
        var entry = captured.getValue();
        assertThat(entry.status()).isEqualTo(DeliveryStatus.PERMANENT_FAILURE);
        assertThat(entry.providerMessageId()).isNull();
        assertThat(entry.errorCode()).isEqualTo("BLOCKED");
        assertThat(entry.errorMessage()).isEqualTo("recipient blocked the sender");
        assertThat(entry.outboxId()).isEqualTo(9L);
        assertThat(entry.occurredAt()).isEqualTo(failedAt);
    }

    @Test
    void auditPersistenceFailureDoesNotPropagate() {
        CommunicationAuditRepository repository = mock(CommunicationAuditRepository.class);
        doThrow(new IllegalStateException("db down")).when(repository).record(any());
        CommunicationAuditRecorder recorder = new CommunicationAuditRecorder(repository);

        assertThatCode(() -> recorder.recordSent(message(9L), "provider-9", OffsetDateTime.now(ZoneOffset.UTC)))
                .doesNotThrowAnyException();
        assertThatCode(() -> recorder.recordPermanentFailure(message(9L), "BLOCKED", "blocked",
                OffsetDateTime.now(ZoneOffset.UTC)))
                .doesNotThrowAnyException();
    }

    private CommunicationOutboxMessage message(long id) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new CommunicationOutboxMessage(id, 42L, Channel.SMS,
                NotificationType.LOGIN_SECURITY_ALERT, "+919876543210", "Subject",
                "security message", null, "dedupe-" + id, null,
                DeliveryStatus.SENDING, 0, now, now, null, null, null, now, now);
    }
}
