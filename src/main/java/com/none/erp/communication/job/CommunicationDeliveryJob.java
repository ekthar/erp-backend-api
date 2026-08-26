package com.none.erp.communication.job;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.EmailMessage;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalEmailPort;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
@ConditionalOnBean(TransactionalEmailPort.class)
@ConditionalOnProperty(prefix = "communications.email", name = "worker-enabled", havingValue = "true", matchIfMissing = true)
public class CommunicationDeliveryJob {
    private static final Logger log = LoggerFactory.getLogger(CommunicationDeliveryJob.class);

    private final CommunicationOutboxRepository outboxRepository;
    private final TransactionalEmailPort emailPort;
    private final SesEmailProperties properties;

    public CommunicationDeliveryJob(CommunicationOutboxRepository outboxRepository,
                                    TransactionalEmailPort emailPort,
                                    SesEmailProperties properties) {
        this.outboxRepository = outboxRepository;
        this.emailPort = emailPort;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${communications.email.worker-fixed-delay-ms:5000}")
    public void deliverDueMessages() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime staleBefore = now.minusMinutes(10);
        for (CommunicationOutboxMessage message : outboxRepository.claimDue(50, now, staleBefore)) {
            if (message.channel() != Channel.EMAIL) {
                outboxRepository.markFailure(
                        message.id(), false, "SMS_PROVIDER_NOT_CONFIGURED",
                        "No SMS provider is configured for this deployment", null,
                        properties.getMaxAttempts(), now);
                continue;
            }
            try {
                DeliveryResult result = emailPort.send(new EmailMessage(
                        message.recipient(), message.subject(), message.bodyText(), message.bodyHtml()));
                if (result.accepted()) {
                    outboxRepository.markSent(message.id(), result.providerMessageId(), now);
                } else {
                    markFailure(message, result, now);
                }
            } catch (RuntimeException exception) {
                log.error("Unexpected communication delivery failure for outbox id {}", message.id(), exception);
                outboxRepository.markFailure(
                        message.id(), true, "DELIVERY_WORKER_ERROR",
                        "The delivery worker failed temporarily", now.plusSeconds(properties.getRetryDelaySeconds()),
                        properties.getMaxAttempts(), now);
            }
        }
    }

    private void markFailure(CommunicationOutboxMessage message, DeliveryResult result, OffsetDateTime now) {
        OffsetDateTime nextAttempt = result.retryable()
                ? now.plusSeconds(properties.getRetryDelaySeconds())
                : null;
        outboxRepository.markFailure(
                message.id(),
                result.retryable(),
                result.errorCode(),
                result.errorMessage(),
                nextAttempt,
                properties.getMaxAttempts(),
                now
        );
    }
}
