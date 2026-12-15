package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SmsNotificationServiceTest {
    @Test
    void doesNotQueueWhenSmsIsDisabledOrProviderIsMissing() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        SmsProperties properties = new SmsProperties();
        SmsNotificationService service = new SmsNotificationService(
                repository, provider, properties, new NotificationTemplateService());

        boolean queued = service.enqueueSecurityNotification(42L, 7L, "9876543210",
                NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", "john"));

        assertThat(queued).isFalse();
        verifyNoInteractions(repository, provider);
    }

    @Test
    void queuesNormalizedIndianNumberWhenProviderIsConfigured() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(TransactionalSmsPort.class));
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(true);
        properties.setProvider("future-provider");
        SmsNotificationService service = new SmsNotificationService(
                repository, provider, properties, new NotificationTemplateService());

        boolean queued = service.enqueueSecurityNotification(42L, 7L, "98765 43210",
                NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", "john"));

        assertThat(queued).isTrue();
        verify(repository).countCreatedSince(eq(Channel.SMS), eq("+919876543210"), any());
        verify(repository).enqueue(eq(42L), eq(Channel.SMS), eq(NotificationType.LOGIN_SECURITY_ALERT),
                eq("+919876543210"), isNull(),
                eq("New ERP login detected for john. If this was not you, contact your administrator."),
                isNull(), startsWith("SMS:LOGIN_SECURITY_ALERT:7:"), any());
    }

    @Test
    void rendersSecurityTemplateBodiesFromTheTemplateCatalog() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(TransactionalSmsPort.class));
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(true);
        properties.setProvider("future-provider");
        SmsNotificationService service = new SmsNotificationService(
                repository, provider, properties, new NotificationTemplateService());

        service.enqueueSecurityNotification(42L, 7L, "+919876543210",
                NotificationType.PASSWORD_RESET_REQUESTED, Map.of());
        service.enqueueSecurityNotification(42L, 7L, "+919876543210",
                NotificationType.TWO_FACTOR_OTP, Map.of("code", "654321"));

        verify(repository).enqueue(any(), any(), eq(NotificationType.PASSWORD_RESET_REQUESTED),
                any(), isNull(),
                eq("ERP password reset requested. If this was not you, contact your administrator."),
                isNull(), any(), any());
        verify(repository).enqueue(any(), any(), eq(NotificationType.TWO_FACTOR_OTP),
                any(), isNull(),
                eq("Your ERP verification code is 654321. It can be used only once and expires shortly."),
                isNull(), any(), any());
    }

    @Test
    void silentlyThrottlesRecipientAfterConfiguredLimit() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(TransactionalSmsPort.class));
        when(repository.countCreatedSince(any(), anyString(), any())).thenReturn(5L);
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(true);
        properties.setProvider("future-provider");
        SmsNotificationService service = new SmsNotificationService(
                repository, provider, properties, new NotificationTemplateService());

        boolean queued = service.enqueueSecurityNotification(42L, 7L, "+919876543210",
                NotificationType.PASSWORD_RESET_REQUESTED, Map.of());

        assertThat(queued).isFalse();
        verify(repository, never()).enqueue(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsNonIndianOrInvalidNumbers() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        ObjectProvider<TransactionalSmsPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(TransactionalSmsPort.class));
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(true);
        properties.setProvider("future-provider");
        SmsNotificationService service = new SmsNotificationService(
                repository, provider, properties, new NotificationTemplateService());

        assertThat(service.enqueueSecurityNotification(42L, 7L, "+12025550123",
                NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", "john"))).isFalse();
        assertThat(service.enqueueSecurityNotification(42L, 7L, "12345",
                NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", "john"))).isFalse();
        verify(repository, never()).enqueue(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }
}
