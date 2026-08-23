package com.jvjhs.erp.tax.domain.model;

public record TaxCategory(
        Long id,
        Long organizationId,
        String code,
        String name,
        String hsnSac,
        boolean active,
        Long version
) {
}
