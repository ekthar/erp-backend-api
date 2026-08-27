package com.none.erp.tax.domain.model;

import java.math.BigDecimal;

public record TaxDocument(
        Long id,
        Long organizationId,
        Long storeId,
        Long customerId,
        Long saleId,
        Long registrationId,
        String customerGstin,
        String documentType,
        String invoiceNumber,
        String placeOfSupplyState,
        BigDecimal totalTaxableAmount,
        BigDecimal totalTaxAmount,
        String status,
        Long version
) {
}
