package com.none.erp.tax.gstr.application.service;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import com.none.erp.tax.gstr.domain.model.Gstr2bImport;
import com.none.erp.tax.gstr.domain.model.Gstr2bInvoice;
import com.none.erp.tax.gstr.domain.model.Gstr2bMatchStatus;
import com.none.erp.tax.gstr.domain.repository.Gstr2bRepository;
import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reconciles the invoices of one GSTR-2B import against the books-side purchase invoices
 * (purchase_invoices x purchase_invoice_lines x parties.tax_number) for the same organization
 * and period, and serves the persisted reconciliation result.
 *
 * <p>Matching matrix:
 * <ol>
 *   <li>Exact key (normalized supplier GSTIN + normalized invoice number) found in books and all
 *       amounts within the ±1.00 tolerance -> MATCHED; exact key found but amounts differ
 *       -> MISMATCH.</li>
 *   <li>No exact key: a books invoice sharing the invoice number (other GSTIN) or the GSTIN
 *       (other number) whose total tax is within ±1.00 -> POSSIBLE_MATCH (first unused
 *       candidate wins).</li>
 *   <li>Otherwise -> MISSING_IN_BOOKS.</li>
 * </ol>
 * The ITC at risk is the total 2B tax (IGST+CGST+SGST+cess) of MISMATCH + MISSING_IN_BOOKS rows.
 */
@Service
public class Gstr2bReconciliationService {

    static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("1.00");

    private final Gstr2bRepository gstr2bRepository;
    private final GstrSourceRepository sourceRepository;

    public Gstr2bReconciliationService(Gstr2bRepository gstr2bRepository,
                                       GstrSourceRepository sourceRepository) {
        this.gstr2bRepository = gstr2bRepository;
        this.sourceRepository = sourceRepository;
    }

    @Transactional
    public GstrDto.Gstr2bReconcileResponse reconcile(Long organizationId, Long importId) {
        Gstr2bImport gstrImport = requireImport(organizationId, importId);
        LocalDate from = LocalDate.of(gstrImport.periodYear(), gstrImport.periodMonth(), 1);
        LocalDate to = from.withDayOfMonth(from.lengthOfMonth());

        List<Gstr2bInvoice> invoices = gstr2bRepository.findInvoices(importId);
        List<GstrSourceRepository.BooksPurchaseRow> books =
                sourceRepository.findBooksPurchases(organizationId, from, to);

        BooksIndex booksIndex = BooksIndex.of(books);
        Set<String> usedCandidates = new HashSet<>();

        for (Gstr2bInvoice invoice : invoices) {
            MatchOutcome outcome = match(invoice, booksIndex, usedCandidates);
            gstr2bRepository.updateMatchStatus(invoice.id(), outcome.status(), outcome.note());
        }

        return new GstrDto.Gstr2bReconcileResponse(
                importId,
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MATCHED),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.POSSIBLE_MATCH),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MISMATCH),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MISSING_IN_BOOKS),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.PENDING),
                itcAtRisk(importId));
    }

    public GstrDto.Gstr2bReconciliationResponse reconciliation(Long organizationId, Long importId,
                                                               int page, int size) {
        Gstr2bImport gstrImport = requireImport(organizationId, importId);
        long total = gstr2bRepository.countInvoices(importId, null);
        List<GstrDto.Gstr2bInvoiceRow> rows = gstr2bRepository.pageInvoices(importId, page, size).stream()
                .map(i -> new GstrDto.Gstr2bInvoiceRow(i.id(), i.gstin(), i.invoiceNo(), i.invoiceDate(),
                        i.taxableValue(), i.igst(), i.cgst(), i.sgst(), i.cess(),
                        i.placeOfSupply(), i.docType(), i.matchStatus(), i.matchNote()))
                .toList();
        GstrDto.Gstr2bSummary summary = new GstrDto.Gstr2bSummary(
                total,
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MATCHED),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.POSSIBLE_MATCH),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MISMATCH),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.MISSING_IN_BOOKS),
                gstr2bRepository.countInvoices(importId, Gstr2bMatchStatus.PENDING),
                itcAtRisk(importId));
        return new GstrDto.Gstr2bReconciliationResponse(importId, gstrImport.periodMonth(),
                gstrImport.periodYear(), summary, PageResponse.of(rows, page, size, total));
    }

    // ------------------------------------------------------------------ matching

    MatchOutcome match(Gstr2bInvoice invoice, BooksIndex booksIndex, Set<String> usedCandidates) {
        String key = booksKey(invoice.gstin(), invoice.invoiceNo());
        GstrSourceRepository.BooksPurchaseRow exact = booksIndex.byKey().get(key);
        if (exact != null) {
            if (withinTolerance(invoice, exact)) {
                return new MatchOutcome(Gstr2bMatchStatus.MATCHED,
                        "Matched on supplier GSTIN + invoice number");
            }
            return new MatchOutcome(Gstr2bMatchStatus.MISMATCH,
                    "Found in books on GSTIN + invoice number but tax amounts differ beyond "
                            + AMOUNT_TOLERANCE + ": 2B " + taxHeadSummary(invoice)
                            + " vs books " + booksTaxSummary(exact));
        }
        GstrSourceRepository.BooksPurchaseRow candidate = findCandidate(invoice, booksIndex, usedCandidates);
        if (candidate != null) {
            return new MatchOutcome(Gstr2bMatchStatus.POSSIBLE_MATCH,
                    "Possible match: books invoice " + candidate.invoiceNo()
                            + " (GSTIN " + candidate.supplierGstin() + ") within "
                            + AMOUNT_TOLERANCE + " tax tolerance");
        }
        return new MatchOutcome(Gstr2bMatchStatus.MISSING_IN_BOOKS,
                "No purchase invoice found in books for GSTIN " + invoice.gstin()
                        + " + invoice " + invoice.invoiceNo());
    }

    private GstrSourceRepository.BooksPurchaseRow findCandidate(Gstr2bInvoice invoice, BooksIndex booksIndex,
                                                                Set<String> usedCandidates) {
        String numberKey = booksKey(null, invoice.invoiceNo());
        String gstinKey = booksKey(invoice.gstin(), null);
        for (List<GstrSourceRepository.BooksPurchaseRow> candidates :
                List.of(booksIndex.byInvoiceNo().getOrDefault(numberKey, List.of()),
                        booksIndex.byGstin().getOrDefault(gstinKey, List.of()))) {
            for (GstrSourceRepository.BooksPurchaseRow candidate : candidates) {
                String candidateKey = booksKey(candidate.supplierGstin(), candidate.invoiceNo());
                if (usedCandidates.contains(candidateKey)) {
                    continue;
                }
                if (withinTolerance(invoice, candidate)) {
                    usedCandidates.add(candidateKey);
                    return candidate;
                }
            }
        }
        return null;
    }

    static boolean withinTolerance(Gstr2bInvoice invoice, GstrSourceRepository.BooksPurchaseRow books) {
        return diff(invoice.taxableValue(), books.taxableValue())
                && diff(invoice.igst(), books.igst())
                && diff(invoice.cgst(), books.cgst())
                && diff(invoice.sgst(), books.sgst())
                && diff(invoice.cess(), books.cess());
    }

    private static boolean diff(BigDecimal twoB, BigDecimal books) {
        return twoB.subtract(books == null ? BigDecimal.ZERO : books).abs().compareTo(AMOUNT_TOLERANCE) <= 0;
    }

    private BigDecimal itcAtRisk(Long importId) {
        return gstr2bRepository.sumTaxByStatus(importId,
                List.of(Gstr2bMatchStatus.MISMATCH, Gstr2bMatchStatus.MISSING_IN_BOOKS));
    }

    private Gstr2bImport requireImport(Long organizationId, Long importId) {
        return gstr2bRepository.findImportById(organizationId, importId)
                .orElseThrow(() -> new GstrExceptions.ImportNotFound(importId));
    }

    private static String booksKey(String gstin, String invoiceNo) {
        String normalizedGstin = gstin == null ? "" : gstin.trim().toUpperCase(Locale.ROOT);
        String normalizedNo = invoiceNo == null ? "" : invoiceNo.trim().toUpperCase(Locale.ROOT);
        return normalizedGstin + "|" + normalizedNo;
    }

    private static String taxHeadSummary(Gstr2bInvoice invoice) {
        return "[IGST " + invoice.igst() + ", CGST " + invoice.cgst() + ", SGST " + invoice.sgst()
                + ", CESS " + invoice.cess() + "]";
    }

    private static String booksTaxSummary(GstrSourceRepository.BooksPurchaseRow books) {
        return "[IGST " + books.igst() + ", CGST " + books.cgst() + ", SGST " + books.sgst()
                + ", CESS " + books.cess() + "]";
    }

    record MatchOutcome(Gstr2bMatchStatus status, String note) { }

    /** Lookup structures over the books-side purchase aggregates. */
    record BooksIndex(
            Map<String, GstrSourceRepository.BooksPurchaseRow> byKey,
            Map<String, List<GstrSourceRepository.BooksPurchaseRow>> byInvoiceNo,
            Map<String, List<GstrSourceRepository.BooksPurchaseRow>> byGstin
    ) {
        static BooksIndex of(List<GstrSourceRepository.BooksPurchaseRow> books) {
            Map<String, GstrSourceRepository.BooksPurchaseRow> byKey = new HashMap<>();
            Map<String, List<GstrSourceRepository.BooksPurchaseRow>> byInvoiceNo = new HashMap<>();
            Map<String, List<GstrSourceRepository.BooksPurchaseRow>> byGstin = new HashMap<>();
            for (GstrSourceRepository.BooksPurchaseRow row : books) {
                String key = booksKey(row.supplierGstin(), row.invoiceNo());
                byKey.putIfAbsent(key, row);
                byInvoiceNo.computeIfAbsent(booksKey(null, row.invoiceNo()), k -> new java.util.ArrayList<>())
                        .add(row);
                byGstin.computeIfAbsent(booksKey(row.supplierGstin(), null), k -> new java.util.ArrayList<>())
                        .add(row);
            }
            return new BooksIndex(byKey, byInvoiceNo, byGstin);
        }
    }
}
