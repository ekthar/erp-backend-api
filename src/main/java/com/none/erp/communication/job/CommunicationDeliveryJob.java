package com.none.erp.communication.job;

import com.none.erp.communication.application.service.CommunicationAuditRecorder;
import com.none.erp.communication.application.service.CommunicationOutboxClaimService;
import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.EmailMessage;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalEmailPort;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import com.none.erp.shared.application.service.SystemConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Always registered so its state is observable; it no-ops while SES is
 * disabled or the maintenance switch is off. Claiming is filtered to the
 * EMAIL channel: messages queued for other channels stay untouched until a
 * worker for that channel exists, instead of being failed permanently here.
 */
@Component
public class CommunicationDeliveryJob {
    private static final Logger log = LoggerFactory.getLogger(CommunicationDeliveryJob.class);

    private final CommunicationOutboxRepository outboxRepository;
    private final CommunicationOutboxClaimService claimService;
    private final ObjectProvider<TransactionalEmailPort> emailPortProvider;
    private final SesEmailProperties properties;
    private final CommunicationAuditRecorder auditRecorder;
    private SystemConfigService systemConfigService;

    public CommunicationDeliveryJob(CommunicationOutboxRepository outboxRepository,
                                    CommunicationOutboxClaimService claimService,
                                    ObjectProvider<TransactionalEmailPort> emailPortProvider,
                                    SesEmailProperties properties,
                                    CommunicationAuditRecorder auditRecorder) {
        this.outboxRepository = outboxRepository;
        this.claimService = claimService;
        this.emailPortProvider = emailPortProvider;
        this.properties = properties;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Database override for the email worker tunables (item 58). Optional so direct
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
                        "communications.email.retry-delay-seconds", properties.getRetryDelaySeconds());
    }

    private int maxAttempts() {
        return systemConfigService == null
                ? properties.getMaxAttempts()
                : systemConfigService.getInt(
                        "communications.email.max-attempts", properties.getMaxAttempts());
    }

    private int retentionHours() {
        return systemConfigService == null
                ? properties.getRetentionHours()
                : systemConfigService.getInt(
                        "communications.email.retention-hours", properties.getRetentionHours());
    }

    @Scheduled(fixedDelayString = "${communications.email.worker-fixed-delay-ms:5000}")
    public void deliverDueMessages() {
        TransactionalEmailPort emailPort = emailPortProvider.getIfAvailable();
        if (emailPort == null || !properties.isWorkerEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime staleBefore = now.minusMinutes(10);
        for (CommunicationOutboxMessage message : claimService.claimDue(Channel.EMAIL, 50, now, staleBefore)) {
            try {
                DeliveryResult result = emailPort.send(new EmailMessage(
                        message.recipient(), message.subject(), message.bodyText(), message.bodyHtml()));
                if (result.accepted()) {
                    outboxRepository.markSent(message.id(), result.providerMessageId(), now);
                    auditRecorder.recordSent(message, result.providerMessageId(), now);
                } else {
                    markFailure(message, result, now);
                }
            } catch (RuntimeException exception) {
                log.error("Unexpected communication delivery failure for outbox id {}", message.id(), exception);
                applyFailure(
                        message, true, "DELIVERY_WORKER_ERROR", "The delivery worker failed temporarily",
                        now.plusSeconds(retryDelaySeconds()), now);
            }
        }
    }

    /**
     * Terminal outbox rows keep full message bodies (password-reset links
     * included), so they are purged after a bounded retention window instead
     * of living in the database forever.
     */
    @Scheduled(fixedDelayString = "${communications.email.retention-sweep-delay-ms:600000}")
    public void purgeExpiredMessages() {
        int retention = retentionHours();
        if (retention <= 0) {
            return;
        }
        int purged = outboxRepository.purgeTerminalBefore(
                OffsetDateTime.now(ZoneOffset.UTC).minusHours(retention));
        if (purged > 0) {
            log.info("Purged {} terminal communication outbox rows older than {}h", purged, retention);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reportDeliveryStatus() {
        boolean active = emailPortProvider.getIfAvailable() != null && properties.isWorkerEnabled();
        log.info("Transactional communication delivery active={} region={} workerEnabled={} retentionHours={}",
                active, properties.getRegion(), properties.isWorkerEnabled(), retentionHours());
    }

    private void markFailure(CommunicationOutboxMessage message, DeliveryResult result, OffsetDateTime now) {
        OffsetDateTime nextAttempt = result.retryable()
                ? now.plusSeconds(retryDelaySeconds())
                : null;
        applyFailure(message, result.retryable(), result.errorCode(), result.errorMessage(),
                nextAttempt, now);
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
