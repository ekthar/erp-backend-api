package com.none.erp.licensing.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Read/transition port over the licensing module's {@code subscriptions} table (V99/V558).
 * Backs the subscription expiry job and the {@code assertSubscriptionAllowsTransactions}
 * guard on {@code LicensingContract}.
 */
public interface SubscriptionRepository {

    /** The organization's single subscription row (UNIQUE(organization_id)), if any. */
    Optional<SubscriptionSnapshot> findCurrentByOrganizationId(Long organizationId);

    /**
     * Whether the tenant root row is active. {@code organizations} is a shared reference
     * table (multi-tenant scoping read); a deactivated (erased) organization is a blocking
     * flag for new transactions.
     */
    boolean isOrganizationActive(Long organizationId);

    /**
     * Marks every TRIALING subscription whose {@code trial_ends_at} has lapsed as EXPIRED
     * and returns the transitions (idempotent: already-expired rows are not returned).
     */
    List<SubscriptionTransition> expireLapsedTrials(OffsetDateTime now);

    /**
     * Marks every ACTIVE subscription whose {@code end_date} lapsed more than
     * {@code graceDays} ago as PAST_DUE and returns the transitions.
     */
    List<SubscriptionTransition> markLapsedActivePastDue(OffsetDateTime now, int graceDays);

    /** Point-in-time projection of the subscription status columns the guard needs. */
    record SubscriptionSnapshot(String status, OffsetDateTime trialEndsAt, OffsetDateTime endDate) {
    }

    /** One applied status transition, carrying what the audit row needs. */
    record SubscriptionTransition(Long subscriptionId, Long organizationId, Long planId,
                                  String fromStatus, String toStatus,
                                  OffsetDateTime startDate, OffsetDateTime endDate) {
    }
}
