package com.none.erp.tax.gstr.application.dto;

import com.none.erp.shared.application.dto.PageResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Response payloads for the GSTR toolkit endpoints. */
public final class GstrDto {
    private GstrDto() {}

    // ------------------------------------------------------------------ GSTR-1

    public record Gstr1Response(
            int month,
            int year,
            String filerGstin,
            List<B2bInvoice> b2b,
            List<B2cRatePos> b2cLarge,
            List<B2cRatePos> b2cOthers,
            List<CdnNote> cdnr,
            List<CdnNote> dbnr,
            DocumentsIssued documentsIssued,
            List<String> notes
    ) { }

    /** One B2B invoice with its rate-wise tax split (GSTR-1 table 4). */
    public record B2bInvoice(
            String buyerGstin,
            String invoiceNumber,
            LocalDate invoiceDate,
            String placeOfSupply,
            String reverseCharge,
            BigDecimal invoiceValue,
            List<RateWiseTax> rates
    ) { }

    public record RateWiseTax(
            BigDecimal rate,
            BigDecimal taxableValue,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess
    ) { }

    /** Aggregated B2C row per (rate, place of supply) — GSTR-1 tables 5A/5B and 7. */
    public record B2cRatePos(
            BigDecimal rate,
            String placeOfSupply,
            BigDecimal taxableValue,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess,
            BigDecimal invoiceValue
    ) { }

    /** One credit/debit note (GSTR-1 table 9B / CDNR). */
    public record CdnNote(
            String buyerGstin,
            String noteNumber,
            LocalDate noteDate,
            String placeOfSupply,
            String reverseCharge,
            BigDecimal noteValue,
            List<RateWiseTax> rates
    ) { }

    /** Documents issued summary (GSTR-1 table 13). */
    public record DocumentsIssued(
            long taxInvoicesInPeriod,
            long salesInPeriod,
            List<InvoiceSeries> invoiceSeries
    ) { }

    /**
     * One invoice-number series allocation. sequencesIssued is FY-cumulative from the
     * document-numbering sequence table (next_sequence - 1); a per-month issued count per
     * series is not derivable because allocated numbers are not persisted per period.
     */
    public record InvoiceSeries(
            Long storeId,
            Long registrationId,
            String financialYear,
            String formatPattern,
            long sequencesIssued
    ) { }

    // ------------------------------------------------------------------ GSTR-3B

    public record Gstr3bResponse(
            int month,
            int year,
            List<OutwardRateRow> outwardTaxableSupplies,
            OutwardTotals outwardTotals,
            ItcSummary itcClaimed,
            NetPayable netPayable,
            List<String> notes
    ) { }

    /** Outward taxable supplies by rate (GSTR-3B table 3.1(a)). */
    public record OutwardRateRow(
            BigDecimal rate,
            BigDecimal taxableValue,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst
    ) { }

    public record OutwardTotals(
            BigDecimal taxableValue,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal totalOutputTax
    ) { }

    /** Input tax credit from the purchase-side tax columns (GSTR-3B table 4A). */
    public record ItcSummary(
            long invoiceCount,
            BigDecimal taxableValue,
            BigDecimal igst,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal cess
    ) { }

    public record NetPayable(
            BigDecimal outputIgst,
            BigDecimal outputCgst,
            BigDecimal outputSgst,
            BigDecimal inputIgst,
            BigDecimal inputCgst,
            BigDecimal inputSgst,
            BigDecimal netIgst,
            BigDecimal netCgst,
            BigDecimal netSgst,
            BigDecimal netPayable
    ) { }

    // ------------------------------------------------------------------ GSTR-2B

    public record Gstr2bImportResponse(
            Long importId,
            int periodMonth,
            int periodYear,
            int invoiceCount,
            BigDecimal totalTaxable,
            BigDecimal totalTax,
            OffsetDateTime importedAt
    ) { }

    public record Gstr2bReconcileResponse(
            Long importId,
            long matched,
            long possibleMatch,
            long mismatch,
            long missingInBooks,
            long pending,
            BigDecimal itcAtRisk
    ) { }

    public record Gstr2bReconciliationResponse(
            Long importId,
            int periodMonth,
            int periodYear,
            Gstr2bSummary summary,
            PageResponse<Gstr2bInvoiceRow> invoices
    ) { }

    public record Gstr2bSummary(
            long total,
            long matched,
            long possibleMatch,
            long mismatch,
            long missingInBooks,
            long pending,
            BigDecimal itcAtRisk
    ) { }

    public record Gstr2bInvoiceRow(
            Long id,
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
    ) { }
}
