package com.none.erp.licensing.application.service;

import com.none.erp.licensing.domain.repository.SubscriptionRepository;
import com.none.erp.licensing.domain.repository.SubscriptionRepository.SubscriptionTransition;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Daily subscription expiry enforcement (scheduled like {@code PdcReminderJob}):
 * <ul>
 *   <li>TRIALING subscriptions whose {@code trial_ends_at} has lapsed become EXPIRED;</li>
 *   <li>ACTIVE subscriptions whose {@code end_date} lapsed more than
 *       {@code licensing.expiry.grace-days} ago become PAST_DUE (grace 0 = immediately
 *       after the period end).</li>
 * </ul>
 * The statements are status-guarded so the sweep is idempotent and cheap to re-run;
 * every applied transition is audited through {@link AuditLogWriter}. The guard on
 * {@code LicensingContract.assertSubscriptionAllowsTransactions} reads the same status
 * columns live, so blocking takes effect the moment a status changes.
 */
@Component
public class SubscriptionExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionExpiryJob.class);

    private final SubscriptionRepository subscriptionRepository;
    private final AuditLogWriter auditLogWriter;

    @Value("${licensing.expiry.grace-days:0}")
    private int graceDays;

    public SubscriptionExpiryJob(SubscriptionRepository subscriptionRepository,
                                 AuditLogWriter auditLogWriter) {
        this.subscriptionRepository = subscriptionRepository;
        this.auditLogWriter = auditLogWriter;
    }

    @Scheduled(cron = "${licensing.expiry.cron:0 30 7 * * *}")
    public void enforceExpiry() {
        OffsetDateTime now = OffsetDateTime.now();
        audit(subscriptionRepository.expireLapsedTrials(now));
        audit(subscriptionRepository.markLapsedActivePastDue(now, graceDays));
    }

    private void audit(List<SubscriptionTransition> transitions) {
        for (SubscriptionTransition transition : transitions) {
            auditLogWriter.write(transition.organizationId(), null, "SUBSCRIPTION", transition.subscriptionId(),
                    "STATUS_CHANGE",
                    "{\"status\":\"" + transition.fromStatus() + "\"}",
                    "{\"status\":\"" + transition.toStatus() + "\"}");
        }
        if (!transitions.isEmpty()) {
            log.info("Subscription expiry sweep applied {} transition(s): {}", transitions.size(), transitions);
        }
    }
}
