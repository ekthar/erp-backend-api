package com.none.erp.communication.domain.port;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;

import java.time.OffsetDateTime;
import java.util.List;

public interface CommunicationOutboxRepository {
    Long enqueue(Long organizationId,
                 Channel channel,
                 NotificationType notificationType,
                 String recipient,
                 String subject,
                 String bodyText,
                 String bodyHtml,
                 String dedupeKey,
                 OffsetDateTime createdAt);

    List<CommunicationOutboxMessage> claimDue(Channel channel, int limit, OffsetDateTime now, OffsetDateTime staleBefore);

    void markSent(Long id, String providerMessageId, OffsetDateTime sentAt);

    void markFailure(Long id,
                     boolean retryable,
                     String errorCode,
                     String errorMessage,
                     OffsetDateTime nextAttemptAt,
                     int maxAttempts,
                     OffsetDateTime updatedAt);

    int purgeTerminalBefore(OffsetDateTime cutoff);

    long countCreatedSince(Channel channel, String recipient, OffsetDateTime since);
}
