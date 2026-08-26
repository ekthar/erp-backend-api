package com.none.erp.communication.domain.model;

import java.time.OffsetDateTime;

import static com.none.erp.communication.domain.model.CommunicationModels.Channel;
import static com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import static com.none.erp.communication.domain.model.CommunicationModels.NotificationType;

public record CommunicationOutboxMessage(
        Long id,
        Long organizationId,
        Channel channel,
        NotificationType notificationType,
        String recipient,
        String subject,
        String bodyText,
        String bodyHtml,
        String dedupeKey,
        String providerMessageId,
        DeliveryStatus status,
        int attemptCount,
        OffsetDateTime nextAttemptAt,
        OffsetDateTime lockedAt,
        String lastErrorCode,
        String lastErrorMessage,
        OffsetDateTime sentAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
