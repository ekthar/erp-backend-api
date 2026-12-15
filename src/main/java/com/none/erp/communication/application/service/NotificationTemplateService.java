package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders notification bodies from built-in templates using {@code {{name}}}
 * placeholders, so message wording lives in one place instead of being
 * inlined at every enqueue call site. HTML bodies always escape model values;
 * a missing model value fails the render so broken messages cannot go out.
 */
@Component
public class NotificationTemplateService {

    public record EmailContent(String subject, String textBody, String htmlBody) {
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");

    public EmailContent renderEmail(NotificationType type, Map<String, String> model) {
        return switch (type) {
            case ACCOUNT_CREATED -> new EmailContent(
                    "Your ERP account is ready",
                    render("Your ERP account has been created for {{displayName}}.\n\n"
                            + "Username: {{username}}\n"
                            + "Sign in: {{signInUrl}}\n\n"
                            + "If you did not expect this account, contact your administrator.", model),
                    renderHtml("<p>Your ERP account has been created for <strong>{{displayName}}</strong>.</p>"
                            + "<p><strong>Username:</strong> {{username}}</p>"
                            + "<p><a href=\"{{signInUrl}}\">Sign in to the ERP</a></p>"
                            + "<p>If you did not expect this account, contact your administrator.</p>", model));
            case PASSWORD_RESET_REQUESTED -> new EmailContent(
                    "Reset your ERP password",
                    render("We received a request to reset the password for {{username}}.\n\n"
                            + "Reset your password: {{resetUrl}}\n\n"
                            + "This link expires in {{expiryMinutes}} minutes and can be used only once.\n"
                            + "If you did not request this, you can ignore this email.", model),
                    renderHtml("<p>We received a request to reset the password for <strong>{{username}}</strong>.</p>"
                            + "<p><a href=\"{{resetUrl}}\">Reset your password</a></p>"
                            + "<p>This link expires in {{expiryMinutes}} minutes and can be used only once.</p>"
                            + "<p>If you did not request this, you can ignore this email.</p>", model));
            case TWO_FACTOR_OTP -> new EmailContent(
                    "Your ERP verification code",
                    render("Your ERP verification code is {{code}}.\n\n"
                            + "Enter this code to complete your sign-in for {{username}}.\n"
                            + "This code can be used only once and expires shortly.\n"
                            + "If you did not attempt to sign in, contact your administrator.", model),
                    renderHtml("<p>Your ERP verification code is <strong>{{code}}</strong>.</p>"
                            + "<p>Enter this code to complete your sign-in for <strong>{{username}}</strong>.</p>"
                            + "<p>This code can be used only once and expires shortly.</p>"
                            + "<p>If you did not attempt to sign in, contact your administrator.</p>", model));
            case TASK_ASSIGNED -> new EmailContent(
                    "New ERP task: {{taskTitle}}",
                    render("A new task requires your attention.\n\n"
                            + "Task: {{taskTitle}}\n"
                            + "Event: {{eventType}}\n"
                            + "Open your task list to action it.", model),
                    renderHtml("<p>A new task requires your attention.</p>"
                            + "<p><strong>Task:</strong> {{taskTitle}}</p>"
                            + "<p><strong>Event:</strong> {{eventType}}</p>"
                            + "<p>Open your task list to action it.</p>", model));
            default -> throw new IllegalArgumentException("No email template is configured for " + type);
        };
    }

    public String renderSms(NotificationType type, Map<String, String> model) {
        return switch (type) {
            case PASSWORD_RESET_REQUESTED -> render(
                    "ERP password reset requested. If this was not you, contact your administrator.", model);
            case LOGIN_SECURITY_ALERT -> render(
                    "New ERP login detected for {{username}}. If this was not you, contact your administrator.", model);
            case TWO_FACTOR_OTP -> render(
                    "Your ERP verification code is {{code}}. It can be used only once and expires shortly.", model);
            default -> throw new IllegalArgumentException("No SMS template is configured for " + type);
        };
    }

    private String render(String template, Map<String, String> model) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = model.get(key);
            if (value == null) {
                throw new IllegalArgumentException("Missing template value '" + key + "'");
            }
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    private String renderHtml(String template, Map<String, String> model) {
        Map<String, String> escaped = new HashMap<>();
        for (Map.Entry<String, String> entry : model.entrySet()) {
            escaped.put(entry.getKey(), escapeHtml(entry.getValue()));
        }
        return render(template, escaped);
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
