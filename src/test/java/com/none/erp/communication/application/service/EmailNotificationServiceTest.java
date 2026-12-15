package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmailNotificationServiceTest {
    @Test
    void accountCreatedNotificationDoesNotContainCredentialsAndEscapesUserContent() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        SesEmailProperties properties = new SesEmailProperties();
        properties.setFrontendBaseUrl("https://erp.example.com/");
        EmailNotificationService service = new EmailNotificationService(
                repository, new NotificationTemplateService(), properties);

        service.enqueueAccountCreated(42L, 7L, "user@example.com", "user<1>", "<Admin>");

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(repository).enqueue(eq(42L), eq(Channel.EMAIL), eq(NotificationType.ACCOUNT_CREATED),
                eq("user@example.com"), eq("Your ERP account is ready"), text.capture(), html.capture(),
                eq("ACCOUNT_CREATED:7"), any());
        assertThat(text.getValue()).doesNotContain("password");
        assertThat(html.getValue()).contains("&lt;Admin&gt;").contains("https://erp.example.com/login");
    }

    @Test
    void passwordResetNotificationUsesConfiguredFrontendAndExpiry() {
        CommunicationOutboxRepository repository = mock(CommunicationOutboxRepository.class);
        SesEmailProperties properties = new SesEmailProperties();
        properties.setFrontendBaseUrl("https://erp.example.com");
        properties.setResetTokenMinutes(15);
        EmailNotificationService service = new EmailNotificationService(
                repository, new NotificationTemplateService(), properties);

        service.enqueuePasswordReset(42L, 7L, "user@example.com", "user", "raw-token");

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(repository).enqueue(eq(42L), eq(Channel.EMAIL), eq(NotificationType.PASSWORD_RESET_REQUESTED),
                eq("user@example.com"), eq("Reset your ERP password"), text.capture(), anyString(),
                startsWith("PASSWORD_RESET:7:"), any());
        assertThat(text.getValue()).contains("https://erp.example.com/reset-password?token=raw-token")
                .contains("15 minutes");
    }
}
