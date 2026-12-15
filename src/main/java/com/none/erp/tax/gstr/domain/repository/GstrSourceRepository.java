package com.none.erp.tax.gstr.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Read port over the sale-, purchasing-, and tax-owned tables for the GSTR toolkit
 * (allowlisted cross-module reads: sales, sale_taxes, tax_documents, tax_document_lines,
 * gst_registrations, invoice_number_sequences, purchase_invoices, purchase_invoice_lines,
 * suppliers, parties). Strictly scoped by organization_id and business/invoice date range.
 */
public interface GstrSourceRepository {

    /**
     * Rate-wise outward supply buckets from sales x sale_taxes, grouped by store + GST rate.
     * When {@code excludeB2b} the sales that carry a tax document with a buyer GSTIN are excluded
     * (those surface in the GSTR-1 B2B section instead).
     */
    List<OutwardBucket> findOutwardBuckets(Long organizationId, LocalDate from, LocalDate to, boolean excludeB2b);

    /** Inter-state B2C candidate rows: large invoices (>2,50,000) with IGST, not B2B, per sale + rate. */
    List<B2cLargeRow> findB2cLargeRows(Long organizationId, LocalDate from, LocalDate to, BigDecimal largeInvoiceThreshold);

    long countSales(Long organizationId, LocalDate from, LocalDate to);

    long countTaxDocuments(Long organizationId, LocalDate from, LocalDate to);

    /** Per tax-document per-GST-rate aggregates for B2B invoices (document_type = 'TAX_INVOICE'). */
    List<B2bRateRow> findB2bRateRows(Long organizationId, LocalDate from, LocalDate to);

    /** Credit/debit note documents (document_type IN ('CREDIT_NOTE','DEBIT_NOTE')) per rate. */
    List<CdnRateRow> findCdnRateRows(Long organizationId, LocalDate from, LocalDate to);

    /** Invoice-number series allocations for the financial year (document numbering). */
    List<DocumentSeriesRow> findDocumentSeries(Long organizationId, String financialYear);

    /** Active GST registration state per store (place of supply fallback for B2C supplies). */
    List<StoreStateRow> findStoreStateCodes(Long organizationId);

    /** The organization's own (filer) GSTIN, if any active registration exists. */
    Optional<String> findFilerGstin(Long organizationId);

    /** Books-side purchases aggregated per (supplier GSTIN, invoice number) for reconciliation. */
    List<BooksPurchaseRow> findBooksPurchases(Long organizationId, LocalDate from, LocalDate to);

    /** ITC totals from the purchase-side CGST/SGST/IGST/cess columns for the period. */
    ItcTotals findItcTotals(Long organizationId, LocalDate from, LocalDate to);

    /** One (store, rate) outward bucket: sums of the component tax snapshots. */
    record OutwardBucket(
            Long storeId,
            BigDecimal gstRate,
            BigDecimal taxableAmount,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst
    ) { }

    /** One (sale, rate) row for large inter-state B2C invoices. */
    record B2cLargeRow(
            Long storeId,
            String saleNo,
            BigDecimal invoiceValue,
            BigDecimal gstRate,
            BigDecimal taxableAmount,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst
    ) { }

    /** Per tax-document + rate aggregate of the tax document lines. */
    record B2bRateRow(
            Long documentId,
            String invoiceNumber,
            String buyerGstin,
            String placeOfSupplyState,
            LocalDate invoiceDate,
            BigDecimal gstRate,
            BigDecimal taxableAmount,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess
    ) { }

    /** Per credit/debit-note document + rate aggregate. */
    record CdnRateRow(
            Long documentId,
            String documentType,
            String invoiceNumber,
            String buyerGstin,
            String placeOfSupplyState,
            LocalDate noteDate,
            BigDecimal gstRate,
            BigDecimal taxableAmount,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess
    ) { }

    /** One invoice-number series allocation (document numbering, FY-cumulative). */
    record DocumentSeriesRow(
            Long storeId,
            Long registrationId,
            String financialYear,
            String formatPattern,
            long sequencesIssued
    ) { }

    record StoreStateRow(Long storeId, String stateCode) { }

    /** Books-side purchase invoice aggregate used as the reconciliation counterpart. */
    record BooksPurchaseRow(
            String supplierGstin,
            String invoiceNo,
            LocalDate invoiceDate,
            BigDecimal taxableValue,
            BigDecimal igst,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal cess,
            BigDecimal invoiceValue
    ) { }

    record ItcTotals(
            long invoiceCount,
            BigDecimal taxableValue,
            BigDecimal igst,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal cess
    ) {
        public ItcTotals {
            if (taxableValue == null) taxableValue = BigDecimal.ZERO;
            if (igst == null) igst = BigDecimal.ZERO;
            if (cgst == null) cgst = BigDecimal.ZERO;
            if (sgst == null) sgst = BigDecimal.ZERO;
            if (cess == null) cess = BigDecimal.ZERO;
        }
    }
}
