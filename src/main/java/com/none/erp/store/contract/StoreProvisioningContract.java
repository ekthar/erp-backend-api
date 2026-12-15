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

    /**
     * Fills in business details on an already-provisioned store. Used by public
     * registration after the first admin exists, so {@code updated_by} can reference a
     * real user. Only non-null values replace the current column values.
     *
     * @param organizationId the organization that owns the store
     * @param storeId        the store to update
     * @param profile        GSTIN, phone, email, and/or address to attach
     * @throws IllegalArgumentException when the store does not belong to the organization
     */
    void updateStoreProfile(Long organizationId, Long storeId, StoreProfile profile);

    /**
     * First store id for an organization, used by activation to attach the address,
     * phone, and GST registration collected after signup.
     */
    java.util.Optional<Long> findFirstStoreId(Long organizationId);

    /** Optional business details collected during registration. */
    record StoreProfile(String gstin, String phone, String email, Long addressId) {
    }
}
