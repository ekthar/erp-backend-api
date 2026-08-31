package com.none.erp.communication.domain.model;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;

import java.time.OffsetDateTime;

/**
 * Durable audit trail row for a terminal communication delivery outcome.
 * Outbox rows are retention-purged, so this record is what survives to
 * answer "was this message actually sent to this recipient?".
 */
public record CommunicationDeliveryAuditEntry(
        Long organizationId,
        Channel channel,
        NotificationType notificationType,
        String recipient,
        String subject,
        String providerMessageId,
        DeliveryStatus status,
        String errorCode,
        String errorMessage,
        Long outboxId,
        OffsetDateTime occurredAt
) {
}
