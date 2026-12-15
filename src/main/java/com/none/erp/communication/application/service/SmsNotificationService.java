package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import com.none.erp.communication.infrastructure.phone.IndianPhoneNumberNormalizer;
import com.none.erp.shared.application.service.SystemConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

@Service
public class SmsNotificationService {
    private static final Logger log = LoggerFactory.getLogger(SmsNotificationService.class);

    private final CommunicationOutboxRepository outboxRepository;
    private final ObjectProvider<TransactionalSmsPort> smsPortProvider;
    private final SmsProperties properties;
    private final NotificationTemplateService templates;
    private SystemConfigService systemConfigService;

    public SmsNotificationService(CommunicationOutboxRepository outboxRepository,
                                  ObjectProvider<TransactionalSmsPort> smsPortProvider,
                                  SmsProperties properties,
                                  NotificationTemplateService templates) {
        this.outboxRepository = outboxRepository;
        this.smsPortProvider = smsPortProvider;
        this.properties = properties;
        this.templates = templates;
    }

    /**
     * Database override for the SMS rate limit (item 58). Optional so direct constructions in
     * tests keep working with the file-based default.
     */
    @Autowired(required = false)
    public void setSystemConfigService(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    private int maxRequestsPerHour() {
        return systemConfigService == null
                ? properties.getMaxRequestsPerHour()
                : systemConfigService.getInt(
                        "communications.sms.max-requests-per-hour", properties.getMaxRequestsPerHour());
    }

    /**
     * Queues only authentication-security messages and never throws: login and
     * password reset must not fail because a notification could not be queued.
     * Unexpected persistence errors are logged and swallowed here.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean enqueueSecurityNotification(Long organizationId,
                                               Long userId,
                                               String phoneNumber,
                                               NotificationType notificationType,
                                               Map<String, String> model) {
        try {
            return queueSecurityNotification(organizationId, userId, phoneNumber, notificationType, model);
        } catch (RuntimeException exception) {
            log.warn("Could not queue SMS security notification for user {}; authentication continues unaffected",
                    userId, exception);
            return false;
        }
    }

    private boolean queueSecurityNotification(Long organizationId,
                                              Long userId,
                                              String phoneNumber,
                                              NotificationType notificationType,
                                              Map<String, String> model) {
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
                >= Math.max(1, maxRequestsPerHour())) {
            return false;
        }
        String textBody = templates.renderSms(notificationType, model);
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
                || notificationType == NotificationType.LOGIN_SECURITY_ALERT
                || notificationType == NotificationType.TWO_FACTOR_OTP;
    }
}
