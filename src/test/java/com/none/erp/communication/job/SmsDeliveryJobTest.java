package com.none.erp.communication.job;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SmsDeliveryJobTest {
    @Test
    void remainsInactiveWithoutConfiguredProvider() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        SmsProperties properties = configuredProperties();
        SmsDeliveryJob job = new SmsDeliveryJob(repository, provider, properties);

        job.deliverDueMessages();

        verifyNoInteractions(repository);
    }

    @Test
    void sendsAndMarksAcceptedMessage() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        TransactionalSmsPort smsPort = mock(TransactionalSmsPort.class);
        when(provider.getIfAvailable()).thenReturn(smsPort);
        when(repository.claimDue(eq(Channel.SMS), eq(50), any(), any())).thenReturn(List.of(message(9L)));
        when(smsPort.send(any())).thenReturn(DeliveryResult.accepted("provider-9"));
        SmsDeliveryJob job = new SmsDeliveryJob(repository, provider, configuredProperties());

        job.deliverDueMessages();

        verify(repository).markSent(eq(9L), eq("provider-9"), any());
        verify(repository, never()).markFailure(any(), anyBoolean(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void recordsRetryableProviderFailure() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        TransactionalSmsPort smsPort = mock(TransactionalSmsPort.class);
        when(provider.getIfAvailable()).thenReturn(smsPort);
        when(repository.claimDue(eq(Channel.SMS), eq(50), any(), any())).thenReturn(List.of(message(10L)));
        when(smsPort.send(any())).thenReturn(DeliveryResult.retryableFailure("RATE_LIMIT", "retry"));
        SmsProperties properties = configuredProperties();
        SmsDeliveryJob job = new SmsDeliveryJob(repository, provider, properties);

        job.deliverDueMessages();

        verify(repository).markFailure(eq(10L), eq(true), eq("RATE_LIMIT"), eq("retry"),
                any(), eq(properties.getMaxAttempts()), any());
    }

    private SmsProperties configuredProperties() {
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(true);
        properties.setProvider("future-provider");
        return properties;
    }

    private CommunicationOutboxMessage message(long id) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new CommunicationOutboxMessage(id, 42L, Channel.SMS,
                NotificationType.LOGIN_SECURITY_ALERT, "+919876543210", null,
                "security message", null, "dedupe-" + id, null,
                DeliveryStatus.SENDING, 0, now, now, null, null, null, now, now);
    }
}
