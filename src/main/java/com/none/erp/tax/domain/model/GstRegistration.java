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
}
