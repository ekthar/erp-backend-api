package com.none.erp.communication.domain.model;

import java.util.Objects;

public final class CommunicationModels {
    private CommunicationModels() {
    }

    public enum Channel {
        EMAIL,
        SMS
    }

    public enum NotificationType {
        ACCOUNT_CREATED,
        PASSWORD_RESET_REQUESTED,
        LOGIN_SECURITY_ALERT,
        EMAIL_VERIFICATION,
        SECURITY_ALERT,
        TWO_FACTOR_OTP,
        TASK_ASSIGNED
    }

    public enum DeliveryStatus {
        PENDING,
        SENDING,
        SENT,
        RETRYABLE_FAILURE,
        PERMANENT_FAILURE
    }

    public record EmailMessage(
            String to,
            String subject,
            String textBody,
            String htmlBody
    ) {
        public EmailMessage {
            Objects.requireNonNull(to, "to must not be null");
            Objects.requireNonNull(subject, "subject must not be null");
            Objects.requireNonNull(textBody, "textBody must not be null");
            if (to.isBlank() || subject.isBlank() || textBody.isBlank()) {
                throw new IllegalArgumentException("Email recipient, subject, and text body must not be blank");
            }
        }
    }

    public record SmsMessage(
            String to,
            String textBody
    ) {
        public SmsMessage {
            Objects.requireNonNull(to, "to must not be null");
            Objects.requireNonNull(textBody, "textBody must not be null");
            if (to.isBlank() || textBody.isBlank()) {
                throw new IllegalArgumentException("SMS recipient and text body must not be blank");
            }
        }
    }

    public record DeliveryResult(
            String providerMessageId,
            boolean accepted,
            boolean retryable,
            String errorCode,
            String errorMessage
    ) {
        public static DeliveryResult accepted(String providerMessageId) {
            return new DeliveryResult(providerMessageId, true, false, null, null);
        }

        public static DeliveryResult retryableFailure(String errorCode, String errorMessage) {
            return new DeliveryResult(null, false, true, errorCode, errorMessage);
        }

        public static DeliveryResult permanentFailure(String errorCode, String errorMessage) {
            return new DeliveryResult(null, false, false, errorCode, errorMessage);
        }
    }
}
