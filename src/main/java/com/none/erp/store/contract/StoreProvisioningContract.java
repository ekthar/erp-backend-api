package com.none.erp.store.contract;

/**
 * Cross-module port for first-store provisioning, owned by the store module. The
 * organization onboarding flow depends on this contract instead of reaching into store
 * tables, keeping the stores writes inside the owning module (same boundary pattern as
 * the other *Contract ports).
 */
public interface StoreProvisioningContract {

    /**
     * Creates the first store/branch for a newly created organization. Optional store
     * attributes (GSTIN, phone, email, address) are left unset.
     *
     * <p>Idempotent: when the code already exists for the organization, the existing
     * store's id is returned and nothing is written.
     *
     * @param organizationId the organization to provision (target org, not the caller's tenant)
     * @param code           store code, unique per organization (stored upper-cased)
     * @param name           store display name
     * @return the store id
     */
    Long provisionFirstStore(Long organizationId, String code, String name);
}
