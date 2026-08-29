package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class EmailNotificationService {
    private final CommunicationOutboxRepository outboxRepository;
    private final SesEmailProperties properties;

    public EmailNotificationService(CommunicationOutboxRepository outboxRepository,
                                    SesEmailProperties properties) {
        this.outboxRepository = outboxRepository;
        this.properties = properties;
    }

    public Long enqueueAccountCreated(Long organizationId, Long userId, String email, String username, String displayName) {
        String displayNameValue = displayName == null || displayName.isBlank() ? username : displayName;
        String safeName = escapeHtml(displayNameValue);
        String text = "Your ERP account has been created for " + displayNameValue + ".\n\n"
                + "Username: " + username + "\n"
                + "Sign in: " + signInUrl() + "\n\n"
                + "If you did not expect this account, contact your administrator.";
        String html = "<p>Your ERP account has been created for <strong>" + safeName + "</strong>.</p>"
                + "<p><strong>Username:</strong> " + escapeHtml(username) + "</p>"
                + "<p><a href=\"" + escapeHtml(signInUrl()) + "\">Sign in to the ERP</a></p>"
                + "<p>If you did not expect this account, contact your administrator.</p>";
        return enqueue(organizationId, NotificationType.ACCOUNT_CREATED, email,
                "Your ERP account is ready", text, html, "ACCOUNT_CREATED:" + userId);
    }

    public Long enqueuePasswordReset(Long organizationId,
                                     Long userId,
                                     String email,
                                     String username,
                                     String rawToken) {
        String resetUrl = baseUrl() + "/reset-password?token=" + rawToken;
        String text = "We received a request to reset the password for " + username + ".\n\n"
                + "Reset your password: " + resetUrl + "\n\n"
                + "This link expires in " + properties.getResetTokenMinutes() + " minutes and can be used only once.\n"
                + "If you did not request this, you can ignore this email.";
        String html = "<p>We received a request to reset the password for <strong>"
                + escapeHtml(username) + "</strong>.</p>"
                + "<p><a href=\"" + escapeHtml(resetUrl) + "\">Reset your password</a></p>"
                + "<p>This link expires in " + properties.getResetTokenMinutes() + " minutes and can be used only once.</p>"
                + "<p>If you did not request this, you can ignore this email.</p>";
        return enqueue(organizationId, NotificationType.PASSWORD_RESET_REQUESTED, email,
                "Reset your ERP password", text, html,
                "PASSWORD_RESET:" + userId + ":" + UUID.randomUUID());
    }

    public Long enqueueTwoFactorOtp(Long organizationId,
                                    Long userId,
                                    String email,
                                    String username,
                                    String code) {
        String text = "Your ERP verification code is " + code + ".\n\n"
                + "Enter this code to complete your sign-in for " + username + ".\n"
                + "This code can be used only once and expires shortly.\n"
                + "If you did not attempt to sign in, contact your administrator.";
        String html = "<p>Your ERP verification code is <strong>" + escapeHtml(code) + "</strong>.</p>"
                + "<p>Enter this code to complete your sign-in for <strong>" + escapeHtml(username) + "</strong>.</p>"
                + "<p>This code can be used only once and expires shortly.</p>"
                + "<p>If you did not attempt to sign in, contact your administrator.</p>";
        return enqueue(organizationId, NotificationType.TWO_FACTOR_OTP, email,
                "Your ERP verification code", text, html,
                "TWO_FACTOR_OTP:" + userId + ":" + UUID.randomUUID());
    }

    private Long enqueue(Long organizationId,
                         NotificationType notificationType,
                         String email,
                         String subject,
                         String text,
                         String html,
                         String dedupeKey) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("A recipient email address is required for this notification");
        }
        return outboxRepository.enqueue(
                organizationId,
                Channel.EMAIL,
                notificationType,
                email.trim(),
                subject,
                text,
                html,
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

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
