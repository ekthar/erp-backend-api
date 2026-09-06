package com.none.erp.tax.gstr.application.service;

import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import com.none.erp.tax.gstr.domain.model.Gstr2bImport;
import com.none.erp.tax.gstr.domain.model.Gstr2bInvoice;
import com.none.erp.tax.gstr.domain.model.Gstr2bMatchStatus;
import com.none.erp.tax.gstr.domain.repository.Gstr2bRepository;
import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Gstr2bReconciliationServiceTest {

    private static final Long ORG = 42L;
    private static final Long IMPORT_ID = 9L;
    private static final LocalDate DATE = LocalDate.of(2026, 8, 15);

    @Mock
    private Gstr2bRepository gstr2bRepository;

    @Mock
    private GstrSourceRepository sourceRepository;

    private Gstr2bReconciliationService service;

    @BeforeEach
    void setUp() {
        service = new Gstr2bReconciliationService(gstr2bRepository, sourceRepository);
        Gstr2bImport gstrImport = new Gstr2bImport(IMPORT_ID, ORG, 8, 2026, 7L, null,
                4, BigDecimal.ZERO, BigDecimal.ZERO, "{}");
        lenient().when(gstr2bRepository.findImportById(ORG, IMPORT_ID)).thenReturn(Optional.of(gstrImport));
        lenient().when(sourceRepository.findBooksPurchases(ORG,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31))).thenReturn(books());
    }

    @Test
    void reconcileAppliesFullMatchingMatrix() {
        when(gstr2bRepository.findInvoices(IMPORT_ID)).thenReturn(invoices());
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MATCHED)).thenReturn(2L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.POSSIBLE_MATCH)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISMATCH)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISSING_IN_BOOKS)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.PENDING)).thenReturn(0L);
        when(gstr2bRepository.sumTaxByStatus(eq(IMPORT_ID),
                eq(List.of(Gstr2bMatchStatus.MISMATCH, Gstr2bMatchStatus.MISSING_IN_BOOKS))))
                .thenReturn(new BigDecimal("999.00"));

        GstrDto.Gstr2bReconcileResponse response = service.reconcile(ORG, IMPORT_ID);

        assertThat(response.matched()).isEqualTo(2);
        assertThat(response.possibleMatch()).isEqualTo(1);
        assertThat(response.mismatch()).isEqualTo(1);
        assertThat(response.missingInBooks()).isEqualTo(1);
        assertThat(response.pending()).isZero();
        assertThat(response.itcAtRisk()).isEqualByComparingTo("999.00");

        // exact key, amounts within tolerance -> MATCHED
        assertThat(outcome(1L).status()).isEqualTo(Gstr2bMatchStatus.MATCHED);
        // exact key, tax differs beyond tolerance -> MISMATCH
        assertThat(outcome(2L).status()).isEqualTo(Gstr2bMatchStatus.MISMATCH);
        // no exact key, same invoice number under a different GSTIN within tolerance -> POSSIBLE_MATCH
        assertThat(outcome(3L).status()).isEqualTo(Gstr2bMatchStatus.POSSIBLE_MATCH);
        // no plausible books counterpart -> MISSING_IN_BOOKS
        assertThat(outcome(4L).status()).isEqualTo(Gstr2bMatchStatus.MISSING_IN_BOOKS);
        // boundary: exact key with a 1.00 tax difference is still within tolerance -> MATCHED
        assertThat(outcome(5L).status()).isEqualTo(Gstr2bMatchStatus.MATCHED);
    }

    @Test
    void reconcilePersistsStatusesForEveryTwoBInvoice() {
        when(gstr2bRepository.findInvoices(IMPORT_ID)).thenReturn(invoices());
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MATCHED)).thenReturn(0L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.POSSIBLE_MATCH)).thenReturn(0L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISMATCH)).thenReturn(0L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISSING_IN_BOOKS)).thenReturn(0L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.PENDING)).thenReturn(0L);
        when(gstr2bRepository.sumTaxByStatus(eq(IMPORT_ID), anyList())).thenReturn(BigDecimal.ZERO);

        service.reconcile(ORG, IMPORT_ID);

        verify(gstr2bRepository).updateMatchStatus(eq(1L), eq(Gstr2bMatchStatus.MATCHED), noteArg());
        verify(gstr2bRepository).updateMatchStatus(eq(2L), eq(Gstr2bMatchStatus.MISMATCH), noteArg());
        verify(gstr2bRepository).updateMatchStatus(eq(3L), eq(Gstr2bMatchStatus.POSSIBLE_MATCH), noteArg());
        verify(gstr2bRepository).updateMatchStatus(eq(4L), eq(Gstr2bMatchStatus.MISSING_IN_BOOKS), noteArg());
    }

    @Test
    void reconciliationReturnsPagedRowsAndSummary() {
        when(gstr2bRepository.countInvoices(IMPORT_ID, null)).thenReturn(5L);
        when(gstr2bRepository.pageInvoices(IMPORT_ID, 0, 20)).thenReturn(invoices());
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MATCHED)).thenReturn(2L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.POSSIBLE_MATCH)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISMATCH)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.MISSING_IN_BOOKS)).thenReturn(1L);
        when(gstr2bRepository.countInvoices(IMPORT_ID, Gstr2bMatchStatus.PENDING)).thenReturn(0L);
        when(gstr2bRepository.sumTaxByStatus(eq(IMPORT_ID), anyList())).thenReturn(new BigDecimal("90.00"));

        GstrDto.Gstr2bReconciliationResponse response = service.reconciliation(ORG, IMPORT_ID, 0, 20);

        assertThat(response.importId()).isEqualTo(IMPORT_ID);
        assertThat(response.summary().total()).isEqualTo(5);
        assertThat(response.summary().itcAtRisk()).isEqualByComparingTo("90.00");
        assertThat(response.invoices().content()).hasSize(5);
        assertThat(response.invoices().totalElements()).isEqualTo(5);
    }

    @Test
    void unknownImportFailsNotFound() {
        when(gstr2bRepository.findImportById(ORG, 404L)).thenReturn(Optional.empty());
        org.assertj.core.api.Assertions
                .assertThatThrownBy(() -> service.reconcile(ORG, 404L))
                .isInstanceOf(GstrExceptions.ImportNotFound.class);
    }

    // ------------------------------------------------------------------ helpers

    private Gstr2bReconciliationService.MatchOutcome outcome(long invoiceId) {
        Gstr2bInvoice invoice = invoices().stream()
                .filter(i -> i.id().equals(invoiceId))
                .findFirst()
                .orElseThrow();
        return service.match(invoice, Gstr2bReconciliationService.BooksIndex.of(books()),
                new java.util.HashSet<>());
    }

    private static String noteArg() {
        return argThat(note -> note != null && !note.isBlank());
    }

    private List<Gstr2bInvoice> invoices() {
        return List.of(
                // 1: exact key, amounts match -> MATCHED
                invoice(1L, "27AAAAA0000A1Z5", "INV-1", "1000.00", "180", "0", "0"),
                // 2: exact key, IGST differs (180 vs 300) -> MISMATCH
                invoice(2L, "27AAAAA0000A1Z5", "INV-2", "500.00", "180", "0", "0"),
                // 3: invoice number exists under another GSTIN, amounts match -> POSSIBLE_MATCH
                invoice(3L, "27BBBBB0000B1Z4", "INV-9", "200.00", "0", "18", "18"),
                // 4: nothing in books -> MISSING_IN_BOOKS
                invoice(4L, "27DDDDD0000D1Z2", "INV-404", "750.00", "0", "67.50", "67.50"),
                // 5: exact key, 1.00 IGST difference (tolerance boundary) -> MATCHED
                invoice(5L, "27AAAAA0000A1Z5", "INV-5", "100.00", "19.00", "0", "0"));
    }

    private static Gstr2bInvoice invoice(Long id, String gstin, String invoiceNo,
                                         String taxable, String igst, String cgst, String sgst) {
        return new Gstr2bInvoice(id, IMPORT_ID, gstin, invoiceNo, DATE,
                new BigDecimal(taxable), new BigDecimal(igst), new BigDecimal(cgst),
                new BigDecimal(sgst), BigDecimal.ZERO, "27", "B2B",
                Gstr2bMatchStatus.PENDING.name(), null);
    }

    private List<GstrSourceRepository.BooksPurchaseRow> books() {
        return List.of(
                new GstrSourceRepository.BooksPurchaseRow("27AAAAA0000A1Z5", "INV-1", DATE,
                        new BigDecimal("1000.00"), new BigDecimal("180"), BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1180.00")),
                new GstrSourceRepository.BooksPurchaseRow("27AAAAA0000A1Z5", "INV-2", DATE,
                        new BigDecimal("500.00"), new BigDecimal("300"), BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("800.00")),
                // invoice number INV-9 recorded under a different supplier GSTIN
                new GstrSourceRepository.BooksPurchaseRow("27CCCCC0000C1Z3", "INV-9", DATE,
                        new BigDecimal("200.00"), BigDecimal.ZERO, new BigDecimal("18"),
                        new BigDecimal("18"), BigDecimal.ZERO, new BigDecimal("236.00")),
                // exact key for INV-5 with 1.00 IGST difference
                new GstrSourceRepository.BooksPurchaseRow("27AAAAA0000A1Z5", "INV-5", DATE,
                        new BigDecimal("100.00"), new BigDecimal("18.00"), BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("118.00")));
    }
}
