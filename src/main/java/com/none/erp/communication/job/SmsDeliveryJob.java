package com.none.erp.communication.job;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.SmsMessage;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import com.none.erp.communication.domain.port.TransactionalSmsPort;
import com.none.erp.communication.infrastructure.config.SmsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
public class SmsDeliveryJob {
    private static final Logger log = LoggerFactory.getLogger(SmsDeliveryJob.class);

    private final CommunicationOutboxRepository outboxRepository;
    private final ObjectProvider<TransactionalSmsPort> smsPortProvider;
    private final SmsProperties properties;

    public SmsDeliveryJob(CommunicationOutboxRepository outboxRepository,
                          ObjectProvider<TransactionalSmsPort> smsPortProvider,
                          SmsProperties properties) {
        this.outboxRepository = outboxRepository;
        this.smsPortProvider = smsPortProvider;
        this.properties = properties;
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
        for (CommunicationOutboxMessage message : outboxRepository.claimDue(Channel.SMS, 50, now, staleBefore)) {
            try {
                DeliveryResult result = smsPort.send(new SmsMessage(message.recipient(), message.bodyText()));
                if (result.accepted()) {
                    outboxRepository.markSent(message.id(), result.providerMessageId(), now);
                } else {
                    markFailure(message, result, now);
                }
            } catch (RuntimeException exception) {
                log.error("Unexpected SMS delivery failure for outbox id {}", message.id(), exception);
                outboxRepository.markFailure(
                        message.id(), true, "SMS_DELIVERY_WORKER_ERROR",
                        "The SMS delivery worker failed temporarily",
                        now.plusSeconds(properties.getRetryDelaySeconds()),
                        properties.getMaxAttempts(), now);
            }
        }
    }

    private void markFailure(CommunicationOutboxMessage message, DeliveryResult result, OffsetDateTime now) {
        OffsetDateTime nextAttempt = result.retryable()
                ? now.plusSeconds(properties.getRetryDelaySeconds())
                : null;
        outboxRepository.markFailure(
                message.id(), result.retryable(), result.errorCode(), result.errorMessage(),
                nextAttempt, properties.getMaxAttempts(), now);
    }
}
