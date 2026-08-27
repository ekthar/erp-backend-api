package com.none.erp.tax.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TaxRate(
        Long id,
        Long categoryId,
        String component,
        BigDecimal rate,
        LocalDate validFrom,
        LocalDate validTo,
        Long version,
        Long createdBy,
        Long updatedBy
) {
}
