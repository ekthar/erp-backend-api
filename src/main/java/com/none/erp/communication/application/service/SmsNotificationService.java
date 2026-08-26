package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class SmsNotificationService {
    private final CommunicationOutboxRepository outboxRepository;

    public SmsNotificationService(CommunicationOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    public Long enqueue(Long organizationId,
                        NotificationType notificationType,
                        String phoneNumber,
                        String textBody,
                        String dedupeKey) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new IllegalArgumentException("A recipient phone number is required for this notification");
        }
        if (textBody == null || textBody.isBlank()) {
            throw new IllegalArgumentException("SMS text must not be blank");
        }
        return outboxRepository.enqueue(
                organizationId,
                Channel.SMS,
                notificationType,
                phoneNumber.trim(),
                null,
                textBody,
                null,
                dedupeKey,
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }
}
