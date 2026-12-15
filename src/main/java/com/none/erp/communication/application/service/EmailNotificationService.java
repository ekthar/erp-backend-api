package com.none.erp.communication.application.service;

import com.none.erp.communication.application.service.NotificationTemplateService.EmailContent;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

@Service
public class EmailNotificationService {
    private final CommunicationOutboxRepository outboxRepository;
    private final NotificationTemplateService templates;
    private final SesEmailProperties properties;

    public EmailNotificationService(CommunicationOutboxRepository outboxRepository,
                                    NotificationTemplateService templates,
                                    SesEmailProperties properties) {
        this.outboxRepository = outboxRepository;
        this.templates = templates;
        this.properties = properties;
    }

    public Long enqueueAccountCreated(Long organizationId, Long userId, String email, String username, String displayName) {
        String displayNameValue = displayName == null || displayName.isBlank() ? username : displayName;
        EmailContent content = templates.renderEmail(NotificationType.ACCOUNT_CREATED, Map.of(
                "displayName", displayNameValue,
                "username", username,
                "signInUrl", signInUrl()));
        return enqueue(organizationId, NotificationType.ACCOUNT_CREATED, email, content,
                "ACCOUNT_CREATED:" + userId);
    }

    public Long enqueuePasswordReset(Long organizationId,
                                     Long userId,
                                     String email,
                                     String username,
                                     String rawToken) {
        EmailContent content = templates.renderEmail(NotificationType.PASSWORD_RESET_REQUESTED, Map.of(
                "username", username,
                "resetUrl", baseUrl() + "/reset-password?token=" + rawToken,
                "expiryMinutes", String.valueOf(properties.getResetTokenMinutes())));
        return enqueue(organizationId, NotificationType.PASSWORD_RESET_REQUESTED, email, content,
                "PASSWORD_RESET:" + userId + ":" + UUID.randomUUID());
    }

    public Long enqueueTwoFactorOtp(Long organizationId,
                                    Long userId,
                                    String email,
                                    String username,
                                    String code) {
        EmailContent content = templates.renderEmail(NotificationType.TWO_FACTOR_OTP, Map.of(
                "code", code,
                "username", username));
        return enqueue(organizationId, NotificationType.TWO_FACTOR_OTP, email, content,
                "TWO_FACTOR_OTP:" + userId + ":" + UUID.randomUUID());
    }

    public Long enqueueTaskAssigned(Long organizationId,
                                    Long userId,
                                    String email,
                                    String taskTitle,
                                    String eventType,
                                    Long taskId) {
        EmailContent content = templates.renderEmail(NotificationType.TASK_ASSIGNED, Map.of(
                "taskTitle", taskTitle,
                "eventType", eventType));
        return enqueue(organizationId, NotificationType.TASK_ASSIGNED, email, content,
                "TASK_ASSIGNED:" + taskId + ":" + userId);
    }

    private Long enqueue(Long organizationId,
                         NotificationType notificationType,
                         String email,
                         EmailContent content,
                         String dedupeKey) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("A recipient email address is required for this notification");
        }
        return outboxRepository.enqueue(
                organizationId,
                Channel.EMAIL,
                notificationType,
                email.trim(),
                content.subject(),
                content.textBody(),
                content.htmlBody(),
                dedupeKey,
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }

    private String signInUrl() {
        return baseUrl() + "/login";
    }

    private String baseUrl() {
        String value = properties.getFrontendBaseUrl();
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("communications.email.frontend-base-url must be configured");
        }
        return value.replaceAll("/+$", "");
    }
}
