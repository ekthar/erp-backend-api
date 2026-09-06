package com.none.erp.tax.gstr.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One invoice-level row flattened from a GSTR-2B portal payload. */
public record Gstr2bInvoice(
        Long id,
        Long importId,
        String gstin,
        String invoiceNo,
        LocalDate invoiceDate,
        BigDecimal taxableValue,
        BigDecimal igst,
        BigDecimal cgst,
        BigDecimal sgst,
        BigDecimal cess,
        String placeOfSupply,
        String docType,
        String matchStatus,
        String matchNote
) {
    public Gstr2bInvoice {
        if (taxableValue == null) taxableValue = BigDecimal.ZERO;
        if (igst == null) igst = BigDecimal.ZERO;
        if (cgst == null) cgst = BigDecimal.ZERO;
        if (sgst == null) sgst = BigDecimal.ZERO;
        if (cess == null) cess = BigDecimal.ZERO;
    }

    /** Total tax across the component heads (IGST + CGST + SGST + cess). */
    public BigDecimal totalTax() {
        return igst.add(cgst).add(sgst).add(cess);
    }
}
