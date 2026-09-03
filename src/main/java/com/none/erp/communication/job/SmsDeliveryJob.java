package com.none.erp.communication.job;

import com.none.erp.communication.application.service.CommunicationAuditRecorder;
import com.none.erp.communication.application.service.CommunicationOutboxClaimService;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.SmsMessage;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import com.none.erp.shared.application.service.SystemConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
public class SmsDeliveryJob {
    private static final Logger log = LoggerFactory.getLogger(SmsDeliveryJob.class);

    private final CommunicationOutboxRepository outboxRepository;
    private final CommunicationOutboxClaimService claimService;
    private final ObjectProvider<TransactionalSmsPort> smsPortProvider;
    private final SmsProperties properties;
    private final CommunicationAuditRecorder auditRecorder;
    private SystemConfigService systemConfigService;

    public SmsDeliveryJob(CommunicationOutboxRepository outboxRepository,
                          CommunicationOutboxClaimService claimService,
                          ObjectProvider<TransactionalSmsPort> smsPortProvider,
                          SmsProperties properties,
                          CommunicationAuditRecorder auditRecorder) {
        this.outboxRepository = outboxRepository;
        this.claimService = claimService;
        this.smsPortProvider = smsPortProvider;
        this.properties = properties;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Database override for the SMS worker tunables (item 58). Optional so direct
     * constructions in tests keep working with the file-based defaults.
     */
    @Autowired(required = false)
    public void setSystemConfigService(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    private long retryDelaySeconds() {
        return systemConfigService == null
                ? properties.getRetryDelaySeconds()
                : systemConfigService.getLong(
                        "communications.sms.retry-delay-seconds", properties.getRetryDelaySeconds());
    }

    private int maxAttempts() {
        return systemConfigService == null
                ? properties.getMaxAttempts()
                : systemConfigService.getInt(
                        "communications.sms.max-attempts", properties.getMaxAttempts());
    }

    @Scheduled(fixedDelayString = "${communications.sms.worker-fixed-delay-ms:5000}")
    public void deliverDueMessages() {
        TransactionalSmsPort smsPort = smsPortProvider.getIfAvailable();
        if (smsPort == null || !properties.isEnabled() || !properties.isWorkerEnabled()
                || properties.getProvider() == null || "none".equalsIgnoreCase(properties.getProvider())) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime staleBefore = now.minusMinutes(10);
        for (CommunicationOutboxMessage message : claimService.claimDue(Channel.SMS, 50, now, staleBefore)) {
            try {
                DeliveryResult result = smsPort.send(new SmsMessage(message.recipient(), message.bodyText()));
                if (result.accepted()) {
                    outboxRepository.markSent(message.id(), result.providerMessageId(), now);
                    auditRecorder.recordSent(message, result.providerMessageId(), now);
                } else {
                    markFailure(message, result, now);
                }
            } catch (RuntimeException exception) {
                log.error("Unexpected SMS delivery failure for outbox id {}", message.id(), exception);
                applyFailure(message, true, "SMS_DELIVERY_WORKER_ERROR",
                        "The SMS delivery worker failed temporarily",
                        now.plusSeconds(retryDelaySeconds()), now);
            }
        }
    }

    private void markFailure(CommunicationOutboxMessage message, DeliveryResult result, OffsetDateTime now) {
        OffsetDateTime nextAttempt = result.retryable()
                ? now.plusSeconds(retryDelaySeconds())
                : null;
        applyFailure(message, result.retryable(), result.errorCode(), result.errorMessage(), nextAttempt, now);
    }

    private void applyFailure(CommunicationOutboxMessage message,
                              boolean retryable,
                              String errorCode,
                              String errorMessage,
                              OffsetDateTime nextAttemptAt,
                              OffsetDateTime now) {
        DeliveryStatus outcome = outboxRepository.markFailure(
                message.id(), retryable, errorCode, errorMessage,
                nextAttemptAt, maxAttempts(), now);
        if (outcome == DeliveryStatus.PERMANENT_FAILURE) {
            auditRecorder.recordPermanentFailure(message, errorCode, errorMessage, now);
        }
    }
}
