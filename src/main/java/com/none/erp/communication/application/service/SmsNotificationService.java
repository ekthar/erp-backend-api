package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import com.none.erp.communication.infrastructure.crypto.IndianPhoneNumberNormalizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class SmsNotificationService {
    private final CommunicationOutboxRepository outboxRepository;
    private final ObjectProvider<TransactionalSmsPort> smsPortProvider;
    private final SmsProperties properties;

    public SmsNotificationService(CommunicationOutboxRepository outboxRepository,
                                  ObjectProvider<TransactionalSmsPort> smsPortProvider,
                                  SmsProperties properties) {
        this.outboxRepository = outboxRepository;
        this.smsPortProvider = smsPortProvider;
        this.properties = properties;
    }

    /**
     * Queues only authentication-security messages. It deliberately does not
     * throw when SMS is not configured so login and password reset never become
     * dependent on a future SMS vendor.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean enqueueSecurityNotification(Long organizationId,
                                               Long userId,
                                               String username,
                                               String phoneNumber,
                                               NotificationType notificationType,
                                               String textBody) {
        if (!properties.isEnabled()
                || !"IN".equalsIgnoreCase(properties.getCountry())
                || properties.getProvider() == null
                || "none".equalsIgnoreCase(properties.getProvider())
                || smsPortProvider.getIfAvailable() == null) {
            return false;
        }
        String normalizedPhone = IndianPhoneNumberNormalizer.normalize(phoneNumber).orElse(null);
        if (normalizedPhone == null || !isSecurityNotification(notificationType)) {
            return false;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (outboxRepository.countCreatedSince(Channel.SMS, normalizedPhone, now.minusHours(1))
                >= Math.max(1, properties.getMaxRequestsPerHour())) {
            return false;
        }
        outboxRepository.enqueue(
                organizationId,
                Channel.SMS,
                notificationType,
                normalizedPhone,
                null,
                textBody,
                null,
                "SMS:" + notificationType.name() + ":" + userId + ":" + UUID.randomUUID(),
                now
        );
        return true;
    }

    private boolean isSecurityNotification(NotificationType notificationType) {
        return notificationType == NotificationType.PASSWORD_RESET_REQUESTED
                || notificationType == NotificationType.LOGIN_SECURITY_ALERT;
    }
}
