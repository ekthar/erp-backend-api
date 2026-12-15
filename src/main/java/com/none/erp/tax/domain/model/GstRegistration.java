package com.none.erp.tax.domain.model;

public record GstRegistration(
        Long id,
        Long organizationId,
        Long storeId,
        String gstin,
        String stateCode,
        String legalName,
        boolean active,
        Long version,
        Long createdBy,
        Long updatedBy
) {
    /** Convenience constructor without audit authors (defaults to null). */
    public GstRegistration(Long id, Long organizationId, Long storeId, String gstin,
                           String stateCode, String legalName, boolean active, Long version) {
        this(id, organizationId, storeId, gstin, stateCode, legalName, active, version, null, null);
    }
}
