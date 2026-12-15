package com.none.erp.licensing.domain.repository;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

public interface LicenseRepository {

    /**
     * The plan currently backing the organization: the active/trialing subscription's plan
     * (with the subscription's end date as expiry), or the seeded FREE plan when no
     * subscription exists (null expiry = perpetual).
     */
    Optional<PlanSnapshot> resolveCurrentPlan(Long organizationId);

    Optional<LicenseKeyRow> findActiveByOrganizationId(Long organizationId);

    /**
     * Persists the license key. {@code license_keys} carries UNIQUE(organization_id), so
     * re-issuance upserts the organization's single row (one active license per tenant).
     */
    void insert(LicenseKeyRow row);

    /** Records a successful online verification on the active license row. */
    int recordVerification(Long organizationId, OffsetDateTime verifiedAt);

    /**
     * The quota rule a plan declares for a feature key: absent means ungated, disabled
     * allows nothing, and a {@code null} quotaLimit is unlimited.
     */
    Optional<QuotaRule> findFeatureQuota(Long planId, String featureKey);

    record QuotaRule(boolean enabled, Long quotaLimit) {
    }

    record PlanSnapshot(Long planId, String planCode, String planName, int gracePeriodDays,
                        OffsetDateTime expiresAt, Map<String, Long> features) {
    }

    record LicenseKeyRow(Long id, Long organizationId, String licenseKey, String hardwareFingerprint,
                         OffsetDateTime issuedAt, OffsetDateTime expiresAt, boolean isActive,
                         OffsetDateTime lastVerifiedAt) {
    }
}
