package com.none.erp.tax.gstr.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** One GSTR-2B import: a portal payload flattened for a single (organization, period). */
public record Gstr2bImport(
        Long id,
        Long organizationId,
        int periodMonth,
        int periodYear,
        Long importedBy,
        OffsetDateTime importedAt,
        int invoiceCount,
        BigDecimal totalTaxable,
        BigDecimal totalTax,
        String rawPayload
) {
    public Gstr2bImport {
        if (totalTaxable == null) totalTaxable = BigDecimal.ZERO;
        if (totalTax == null) totalTax = BigDecimal.ZERO;
    }
}
