package com.jvjhs.erp.tax.domain.model;

import java.math.BigDecimal;

public record TaxDocumentLine(
        Long taxDocumentId,
        int lineNo,
        Long productId,
        String hsnSac,
        String taxCategoryCode,
        BigDecimal taxableAmount,
        BigDecimal cgstRate,
        BigDecimal cgstAmount,
        BigDecimal sgstRate,
        BigDecimal sgstAmount,
        BigDecimal igstRate,
        BigDecimal igstAmount,
        BigDecimal cessRate,
        BigDecimal cessAmount
) {
}
