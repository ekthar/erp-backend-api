package com.none.erp.licensing.contract;

/**
 * Cross-module port for plan-driven gating. Consumers (store and user creation) depend on
 * this contract instead of the licensing module's internals. Quota rules come from the
 * organization's resolved plan (paid subscription or the seeded FREE plan); features the
 * plan does not mention are not gated.
 */
public interface LicensingContract {

    /**
     * Ensures the organization may create one more unit of the gated feature. Quota
     * semantics (from {@code plan_features}): a feature absent from the plan is ungated;
     * a disabled feature allows nothing; a {@code NULL} quota_limit is unlimited.
     *
     * @throws com.none.erp.licensing.domain.exception.LicensingExceptions.QuotaExceeded
     *         when the plan's quota for the feature is already fully used
     */
    void assertWithinQuota(Long organizationId, String featureKey, long currentUsage);
}
