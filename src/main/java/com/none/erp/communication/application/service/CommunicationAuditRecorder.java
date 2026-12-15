package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationDeliveryAuditEntry;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationAuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

/**
 * Writes the durable delivery audit trail for terminal communication
 * outcomes. Delivery already happened (or failed permanently) by the time
 * this runs, so persistence problems are logged and swallowed: auditing must
 * never break the delivery loop.
 */
@Service
public class CommunicationAuditRecorder {
    private static final Logger log = LoggerFactory.getLogger(CommunicationAuditRecorder.class);

    private final CommunicationAuditRepository auditRepository;

    public CommunicationAuditRecorder(CommunicationAuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    public void recordSent(CommunicationOutboxMessage message, String providerMessageId, OffsetDateTime sentAt) {
        record(message, DeliveryStatus.SENT, providerMessageId, null, null, sentAt);
    }

    public void recordPermanentFailure(CommunicationOutboxMessage message,
                                       String errorCode,
                                       String errorMessage,
                                       OffsetDateTime at) {
        record(message, DeliveryStatus.PERMANENT_FAILURE, null, errorCode, errorMessage, at);
    }

    private void record(CommunicationOutboxMessage message,
                        DeliveryStatus status,
                        String providerMessageId,
                        String errorCode,
                        String errorMessage,
                        OffsetDateTime occurredAt) {
        try {
            auditRepository.record(new CommunicationDeliveryAuditEntry(
                    message.organizationId(),
                    message.channel(),
                    message.notificationType(),
                    message.recipient(),
                    message.subject(),
                    providerMessageId,
                    status,
                    errorCode,
                    errorMessage,
                    message.id(),
                    occurredAt
            ));
        } catch (RuntimeException exception) {
            log.warn("Could not write communication delivery audit entry for outbox id {}", message.id(), exception);
        }
    }
}
