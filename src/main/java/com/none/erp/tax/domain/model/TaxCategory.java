package com.none.erp.tax.domain.model;

public record TaxCategory(
        Long id,
        Long organizationId,
        String code,
        String name,
        String hsnSac,
        boolean active,
        Long version,
        Long createdBy,
        Long updatedBy
) {
}
