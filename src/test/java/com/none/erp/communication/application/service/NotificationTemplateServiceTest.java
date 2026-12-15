package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationTemplateServiceTest {
    private final NotificationTemplateService templates = new NotificationTemplateService();

    @Test
    void accountCreatedEmailEscapesUserContentInHtml() {
        var content = templates.renderEmail(NotificationType.ACCOUNT_CREATED, Map.of(
                "displayName", "<Admin>", "username", "user<1>", "signInUrl", "https://erp.example.com/login"));

        assertThat(content.subject()).isEqualTo("Your ERP account is ready");
        assertThat(content.textBody()).contains("<Admin>").contains("user<1>").doesNotContain("&lt;");
        assertThat(content.htmlBody()).contains("&lt;Admin&gt;").contains("&lt;1&gt;")
                .contains("href=\"https://erp.example.com/login\"");
    }

    @Test
    void passwordResetEmailIncludesResetUrlAndExpiry() {
        var content = templates.renderEmail(NotificationType.PASSWORD_RESET_REQUESTED, Map.of(
                "username", "john",
                "resetUrl", "https://erp.example.com/reset-password?token=t1",
                "expiryMinutes", "15"));

        assertThat(content.subject()).isEqualTo("Reset your ERP password");
        assertThat(content.textBody())
                .contains("https://erp.example.com/reset-password?token=t1")
                .contains("15 minutes");
        assertThat(content.htmlBody()).contains("Reset your password");
    }

    @Test
    void twoFactorOtpEmailIncludesTheCode() {
        var content = templates.renderEmail(NotificationType.TWO_FACTOR_OTP,
                Map.of("code", "123456", "username", "john"));

        assertThat(content.subject()).isEqualTo("Your ERP verification code");
        assertThat(content.textBody()).contains("123456");
        assertThat(content.htmlBody()).contains("<strong>123456</strong>");
    }

    @Test
    void smsTemplatesRenderTheSecurityCatalog() {
        assertThat(templates.renderSms(NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", "john")))
                .isEqualTo("New ERP login detected for john. If this was not you, contact your administrator.");
        assertThat(templates.renderSms(NotificationType.PASSWORD_RESET_REQUESTED, Map.of()))
                .isEqualTo("ERP password reset requested. If this was not you, contact your administrator.");
        assertThat(templates.renderSms(NotificationType.TWO_FACTOR_OTP, Map.of("code", "654321")))
                .isEqualTo("Your ERP verification code is 654321. It can be used only once and expires shortly.");
    }

    @Test
    void missingModelValueFailsTheRender() {
        assertThatThrownBy(() -> templates.renderEmail(NotificationType.ACCOUNT_CREATED, Map.of("displayName", "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("username");
        assertThatThrownBy(() -> templates.renderSms(NotificationType.TWO_FACTOR_OTP, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("code");
    }

    @Test
    void unknownTemplateCombinationIsRejected() {
        assertThatThrownBy(() -> templates.renderEmail(NotificationType.SECURITY_ALERT, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> templates.renderSms(NotificationType.ACCOUNT_CREATED, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
