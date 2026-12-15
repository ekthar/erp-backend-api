package com.none.erp.licensing.application.service;

import com.none.erp.licensing.domain.repository.SubscriptionRepository;
import com.none.erp.licensing.domain.repository.SubscriptionRepository.SubscriptionTransition;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Subscription expiry job: lapsed trials become EXPIRED, lapsed ACTIVE subscriptions become
 * PAST_DUE after the configured grace, and every applied transition is audited. Idempotent:
 * no lapsed rows means no audit writes.
 */
@ExtendWith(MockitoExtension.class)
class SubscriptionExpiryJobTest {

    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private AuditLogWriter auditLogWriter;

    private SubscriptionExpiryJob job() {
        SubscriptionExpiryJob job = new SubscriptionExpiryJob(subscriptionRepository, auditLogWriter);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "graceDays", 5);
        return job;
    }

    private SubscriptionTransition transition(String from, String to) {
        return new SubscriptionTransition(11L, 42L, 3L, from, to,
                OffsetDateTime.parse("2026-01-01T00:00:00Z"), OffsetDateTime.parse("2026-02-01T00:00:00Z"));
    }

    @Test
    void expiresLapsedTrialsAndAuditsEachTransition() {
        when(subscriptionRepository.expireLapsedTrials(any(OffsetDateTime.class)))
                .thenReturn(List.of(transition("TRIALING", "EXPIRED")));
        when(subscriptionRepository.markLapsedActivePastDue(any(OffsetDateTime.class), eq(5)))
                .thenReturn(List.of());

        job().enforceExpiry();

        verify(subscriptionRepository).expireLapsedTrials(any(OffsetDateTime.class));
        verify(subscriptionRepository).markLapsedActivePastDue(any(OffsetDateTime.class), eq(5));
        verify(auditLogWriter).write(eq(42L), eq(null), eq("SUBSCRIPTION"), eq(11L),
                eq("STATUS_CHANGE"), eq("{\"status\":\"TRIALING\"}"), eq("{\"status\":\"EXPIRED\"}"));
    }

    @Test
    void marksActiveSubscriptionsPastDueAfterTheGraceWindowAndAuditsEachTransition() {
        when(subscriptionRepository.expireLapsedTrials(any(OffsetDateTime.class)))
                .thenReturn(List.of());
        when(subscriptionRepository.markLapsedActivePastDue(any(OffsetDateTime.class), eq(5)))
                .thenReturn(List.of(transition("ACTIVE", "PAST_DUE")));

        job().enforceExpiry();

        verify(auditLogWriter).write(eq(42L), eq(null), eq("SUBSCRIPTION"), eq(11L),
                eq("STATUS_CHANGE"), eq("{\"status\":\"ACTIVE\"}"), eq("{\"status\":\"PAST_DUE\"}"));
    }

    @Test
    void writesNoAuditWhenNothingLapsed() {
        when(subscriptionRepository.expireLapsedTrials(any(OffsetDateTime.class)))
                .thenReturn(List.of());
        when(subscriptionRepository.markLapsedActivePastDue(any(OffsetDateTime.class), eq(5)))
                .thenReturn(List.of());

        job().enforceExpiry();

        verifyNoInteractions(auditLogWriter);
    }
}
