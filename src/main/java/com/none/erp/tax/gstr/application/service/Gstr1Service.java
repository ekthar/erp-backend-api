package com.none.erp.tax.gstr.application.service;

import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * Computes the GSTR-1 return shape from real books data for one organization + period.
 * No persistence: every call re-derives the sections from sales, sale_taxes, tax_documents,
 * tax_document_lines, gst_registrations, and invoice_number_sequences.
 *
 * <p>Documented schema gaps (emitted as notes on the response):
 * <ul>
 *   <li>Reverse charge is not tracked anywhere in the schema, so it is always "N".</li>
 *   <li>The delivery/place-of-supply state of a retail sale is not persisted on {@code sales};
 *       B2C rows fall back to the selling store's GST registration state, and B2C(large)
 *       rows carry a null POS.</li>
 *   <li>Credit/debit notes are read from {@code tax_documents} document types CREDIT_NOTE /
 *       DEBIT_NOTE. The tax module currently generates TAX_INVOICE only, so these sections
 *       are typically empty (zero) rather than wrong.</li>
 *   <li>Per-series issued counts are FY-cumulative from the numbering sequence table; the
 *       per-period issued count per series is not derivable.</li>
 * </ul>
 */
@Service
public class Gstr1Service {

    /** GSTR-1 5A threshold: inter-state invoice value above 2,50,000 goes to B2C(large). */
    static final BigDecimal LARGE_INVOICE_THRESHOLD = new BigDecimal("250000");

    private final GstrSourceRepository sourceRepository;

    public Gstr1Service(GstrSourceRepository sourceRepository) {
        this.sourceRepository = sourceRepository;
    }

    public GstrDto.Gstr1Response export(Long organizationId, int month, int year) {
        LocalDate from = LocalDate.of(year, month, 1);
        LocalDate to = from.withDayOfMonth(from.lengthOfMonth());

        List<GstrDto.B2bInvoice> b2b = buildB2b(sourceRepository.findB2bRateRows(organizationId, from, to));
        List<GstrSourceRepository.B2cLargeRow> largeRows =
                sourceRepository.findB2cLargeRows(organizationId, from, to, LARGE_INVOICE_THRESHOLD);
        List<GstrDto.B2cRatePos> b2cLarge = buildB2cLarge(largeRows);
        List<GstrDto.B2cRatePos> b2cOthers = buildB2cOthers(organizationId, from, to, largeRows);

        List<GstrDto.CdnNote> cdnr = new ArrayList<>();
        List<GstrDto.CdnNote> dbnr = new ArrayList<>();
        splitCdn(sourceRepository.findCdnRateRows(organizationId, from, to), cdnr, dbnr);

        long taxInvoices = sourceRepository.countTaxDocuments(organizationId, from, to);
        long sales = sourceRepository.countSales(organizationId, from, to);
        List<GstrDto.InvoiceSeries> series = buildSeries(organizationId, month, year);

        List<String> notes = buildNotes(b2cLarge, taxInvoices, sales);

        String filerGstin = sourceRepository.findFilerGstin(organizationId).orElse(null);
        return new GstrDto.Gstr1Response(month, year, filerGstin, b2b, b2cLarge, b2cOthers,
                List.copyOf(cdnr), List.copyOf(dbnr),
                new GstrDto.DocumentsIssued(taxInvoices, sales, series), notes);
    }

    // ------------------------------------------------------------------ B2B (table 4)

    private List<GstrDto.B2bInvoice> buildB2b(List<GstrSourceRepository.B2bRateRow> rows) {
        Map<Long, List<GstrSourceRepository.B2bRateRow>> byDocument = new LinkedHashMap<>();
        for (GstrSourceRepository.B2bRateRow row : rows) {
            byDocument.computeIfAbsent(row.documentId(), k -> new ArrayList<>()).add(row);
        }
        List<GstrDto.B2bInvoice> invoices = new ArrayList<>();
        for (List<GstrSourceRepository.B2bRateRow> documentRows : byDocument.values()) {
            GstrSourceRepository.B2bRateRow first = documentRows.get(0);
            BigDecimal invoiceValue = BigDecimal.ZERO;
            List<GstrDto.RateWiseTax> rates = new ArrayList<>();
            for (GstrSourceRepository.B2bRateRow row : documentRows) {
                invoiceValue = invoiceValue.add(row.taxableAmount())
                        .add(row.cgst()).add(row.sgst()).add(row.igst()).add(row.cess());
                rates.add(new GstrDto.RateWiseTax(row.gstRate(), row.taxableAmount(),
                        row.cgst(), row.sgst(), row.igst(), row.cess()));
            }
            invoices.add(new GstrDto.B2bInvoice(
                    first.buyerGstin(),
                    first.invoiceNumber(),
                    first.invoiceDate(),
                    resolvePlaceOfSupply(first.placeOfSupplyState(), first.buyerGstin()),
                    "N",
                    invoiceValue,
                    List.copyOf(rates)));
        }
        return invoices;
    }

    // ------------------------------------------------------------------ B2C (tables 5A/5B, 7)

    private List<GstrDto.B2cRatePos> buildB2cLarge(List<GstrSourceRepository.B2cLargeRow> rows) {
        Map<Key, Aggregator> aggregated = new LinkedHashMap<>();
        for (GstrSourceRepository.B2cLargeRow row : rows) {
            aggregated.computeIfAbsent(new Key(row.gstRate(), null), k -> new Aggregator())
                    .add(row.taxableAmount(), row.cgst(), row.sgst(), row.igst());
        }
        return aggregated.entrySet().stream()
                .map(e -> e.getValue().toRow(e.getKey().rate(), e.getKey().pos()))
                .toList();
    }

    private List<GstrDto.B2cRatePos> buildB2cOthers(Long organizationId, LocalDate from, LocalDate to,
                                                    List<GstrSourceRepository.B2cLargeRow> largeRows) {
        List<GstrSourceRepository.OutwardBucket> buckets =
                sourceRepository.findOutwardBuckets(organizationId, from, to, true);
        Map<Long, String> storeStates = storeStates(organizationId);

        // Subtract the B2C(large) amounts so small B2C rows are not double counted.
        Map<String, GstrSourceRepository.OutwardBucket> largeByStoreRate = new LinkedHashMap<>();
        for (GstrSourceRepository.B2cLargeRow row : largeRows) {
            largeByStoreRate.merge(row.storeId() + "|" + row.gstRate(),
                    new GstrSourceRepository.OutwardBucket(row.storeId(), row.gstRate(),
                            row.taxableAmount(), row.cgst(), row.sgst(), row.igst()),
                    Gstr1Service::addBuckets);
        }

        Map<Key, Aggregator> aggregated = new LinkedHashMap<>();
        for (GstrSourceRepository.OutwardBucket bucket : buckets) {
            GstrSourceRepository.OutwardBucket large =
                    largeByStoreRate.get(bucket.storeId() + "|" + bucket.gstRate());
            GstrSourceRepository.OutwardBucket small = large == null ? bucket : subtractBuckets(bucket, large);
            if (isZero(small.taxableAmount()) && isZero(small.cgst()) && isZero(small.sgst())
                    && isZero(small.igst())) {
                continue;
            }
            String pos = storeStates.get(bucket.storeId());
            aggregated.computeIfAbsent(new Key(small.gstRate(), pos), k -> new Aggregator())
                    .add(small.taxableAmount(), small.cgst(), small.sgst(), small.igst());
        }
        return aggregated.entrySet().stream()
                .map(e -> e.getValue().toRow(e.getKey().rate(), e.getKey().pos()))
                .toList();
    }

    // ------------------------------------------------------------------ CDN (table 9B)

    private void splitCdn(List<GstrSourceRepository.CdnRateRow> rows,
                          List<GstrDto.CdnNote> cdnr, List<GstrDto.CdnNote> dbnr) {
        Map<Long, List<GstrSourceRepository.CdnRateRow>> byDocument = new LinkedHashMap<>();
        for (GstrSourceRepository.CdnRateRow row : rows) {
            byDocument.computeIfAbsent(row.documentId(), k -> new ArrayList<>()).add(row);
        }
        for (List<GstrSourceRepository.CdnRateRow> documentRows : byDocument.values()) {
            GstrSourceRepository.CdnRateRow first = documentRows.get(0);
            BigDecimal noteValue = BigDecimal.ZERO;
            List<GstrDto.RateWiseTax> rates = new ArrayList<>();
            for (GstrSourceRepository.CdnRateRow row : documentRows) {
                noteValue = noteValue.add(row.taxableAmount())
                        .add(row.cgst()).add(row.sgst()).add(row.igst()).add(row.cess());
                rates.add(new GstrDto.RateWiseTax(row.gstRate(), row.taxableAmount(),
                        row.cgst(), row.sgst(), row.igst(), row.cess()));
            }
            GstrDto.CdnNote note = new GstrDto.CdnNote(
                    first.buyerGstin(),
                    first.invoiceNumber(),
                    first.noteDate(),
                    resolvePlaceOfSupply(first.placeOfSupplyState(), first.buyerGstin()),
                    "N",
                    noteValue,
                    List.copyOf(rates));
            if ("DEBIT_NOTE".equalsIgnoreCase(first.documentType())) {
                dbnr.add(note);
            } else {
                cdnr.add(note);
            }
        }
    }

    // ------------------------------------------------------------------ documents issued (table 13)

    private List<GstrDto.InvoiceSeries> buildSeries(Long organizationId, int month, int year) {
        int fyStartYear = month >= 4 ? year : year - 1;
        String financialYear = fyStartYear + "-" + (fyStartYear + 1);
        return sourceRepository.findDocumentSeries(organizationId, financialYear).stream()
                .map(row -> new GstrDto.InvoiceSeries(row.storeId(), row.registrationId(),
                        row.financialYear(), row.formatPattern(), row.sequencesIssued()))
                .toList();
    }

    private List<String> buildNotes(List<GstrDto.B2cRatePos> b2cLarge, long taxInvoices, long sales) {
        List<String> notes = new ArrayList<>();
        notes.add("Reverse charge is always 'N': the schema does not track reverse charge on sales.");
        notes.add("B2C place of supply falls back to the selling store's GST registration state; "
                + "the delivery state is not persisted on sales.");
        if (!b2cLarge.isEmpty()) {
            notes.add("B2C(large) rows are inter-state invoices above 2,50,000 invoice value; "
                    + "their place of supply is null because the customer ship-to state is not persisted.");
        }
        if (taxInvoices < sales) {
            notes.add((sales - taxInvoices) + " completed sale(s) in the period have no generated "
                    + "tax document and therefore do not appear in the B2B/CDN sections; they are "
                    + "included in B2C only when they carry tax snapshots.");
        }
        notes.add("Credit/debit note sections read tax_documents document types CREDIT_NOTE/DEBIT_NOTE; "
                + "the tax module currently generates TAX_INVOICE documents only, so these are typically empty.");
        notes.add("Documents issued: sequencesIssued is FY-cumulative from invoice_number_sequences "
                + "(next_sequence - 1); a per-month issued count per series is not derivable.");
        return notes;
    }

    // ------------------------------------------------------------------ helpers

    private Map<Long, String> storeStates(Long organizationId) {
        Map<Long, String> states = new LinkedHashMap<>();
        for (GstrSourceRepository.StoreStateRow row : sourceRepository.findStoreStateCodes(organizationId)) {
            states.putIfAbsent(row.storeId(), row.stateCode());
        }
        return states;
    }

    /** POS from the persisted state, else derived from the GSTIN's first two digits, else null. */
    static String resolvePlaceOfSupply(String placeOfSupplyState, String gstin) {
        if (placeOfSupplyState != null && !placeOfSupplyState.isBlank()) {
            return placeOfSupplyState.trim();
        }
        if (gstin != null && gstin.length() >= 2) {
            return gstin.substring(0, 2);
        }
        return null;
    }

    private static GstrSourceRepository.OutwardBucket addBuckets(GstrSourceRepository.OutwardBucket a,
                                                                 GstrSourceRepository.OutwardBucket b) {
        return new GstrSourceRepository.OutwardBucket(a.storeId(), a.gstRate(),
                a.taxableAmount().add(b.taxableAmount()),
                a.cgst().add(b.cgst()), a.sgst().add(b.sgst()), a.igst().add(b.igst()));
    }

    private static GstrSourceRepository.OutwardBucket subtractBuckets(GstrSourceRepository.OutwardBucket a,
                                                                      GstrSourceRepository.OutwardBucket b) {
        return new GstrSourceRepository.OutwardBucket(a.storeId(), a.gstRate(),
                a.taxableAmount().subtract(b.taxableAmount()),
                a.cgst().subtract(b.cgst()), a.sgst().subtract(b.sgst()), a.igst().subtract(b.igst()));
    }

    private static boolean isZero(BigDecimal value) {
        return value == null || value.signum() == 0;
    }

    private record Key(BigDecimal rate, String pos) {
        private Key {
            if (rate != null) {
                rate = rate.stripTrailingZeros();
            }
        }
    }

    private static final class Aggregator {
        private BigDecimal taxable = BigDecimal.ZERO;
        private BigDecimal cgst = BigDecimal.ZERO;
        private BigDecimal sgst = BigDecimal.ZERO;
        private BigDecimal igst = BigDecimal.ZERO;

        void add(BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {
            this.taxable = this.taxable.add(nullSafe(taxable));
            this.cgst = this.cgst.add(nullSafe(cgst));
            this.sgst = this.sgst.add(nullSafe(sgst));
            this.igst = this.igst.add(nullSafe(igst));
        }

        GstrDto.B2cRatePos toRow(BigDecimal rate, String pos) {
            return new GstrDto.B2cRatePos(rate, pos, taxable, cgst, sgst, igst,
                    BigDecimal.ZERO, null);
        }

        private static BigDecimal nullSafe(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }

    /** Stable grouping key helper (used for tests and debugging). */
    static String keyOf(BigDecimal rate, String pos) {
        return new StringJoiner("|").add(String.valueOf(rate)).add(Objects.toString(pos, "")).toString();
    }
}
