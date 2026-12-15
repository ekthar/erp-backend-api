package com.none.erp.pdc.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.domain.exception.PdcExceptions;
import com.none.erp.pdc.domain.model.PdcCheque;
import com.none.erp.pdc.domain.model.PdcDayLimit;
import com.none.erp.pdc.domain.repository.PdcChequeRepository;
import com.none.erp.pdc.domain.repository.PdcDayLimitRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PdcServiceTest {

    private static final Long ORG = 42L;
    private static final Long USER = 7L;
    private static final LocalDate CHEQUE_DATE = LocalDate.of(2026, 9, 1);
    private static final LocalDate POST_DATE = LocalDate.of(2026, 10, 1);

    @Mock
    private PdcChequeRepository chequeRepository;

    @Mock
    private PdcDayLimitRepository dayLimitRepository;

    @Mock
    private LedgerPostingContract ledgerPostingContract;

    @Mock
    private AuditLogWriter auditLogWriter;

    private PdcService pdcService;

    @BeforeEach
    void setUp() {
        pdcService = new PdcService(
                chequeRepository,
                dayLimitRepository,
                ledgerPostingContract,
                auditLogWriter,
                new ObjectMapper()
        );
        CurrentUserContext.set(USER, ORG);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createPaymentOverDayLimitIsRejected() {
        when(dayLimitRepository.find(ORG, POST_DATE))
                .thenReturn(Optional.of(dayLimit(POST_DATE, "1000.00")));
        when(chequeRepository.sumOpenPayments(ORG, POST_DATE, null))
                .thenReturn(new BigDecimal("900.00"));

        assertThatThrownBy(() -> pdcService.createPayment(paymentRequest("200.00")))
                .isInstanceOf(PdcExceptions.LimitExceeded.class)
                .hasMessageContaining("1000.00");

        verify(chequeRepository, never()).insert(any(PdcCheque.class));
        verify(ledgerPostingContract, never()).postBalancedEntry(any());
    }

    @Test
    void createPaymentWithinDayLimitInsertsPendingCheque() {
        when(dayLimitRepository.find(ORG, POST_DATE))
                .thenReturn(Optional.of(dayLimit(POST_DATE, "1000.00")));
        when(chequeRepository.sumOpenPayments(ORG, POST_DATE, null))
                .thenReturn(new BigDecimal("800.00"));
        when(chequeRepository.insert(any(PdcCheque.class)))
                .thenAnswer(invocation -> {
                    PdcCheque saved = invocation.getArgument(0);
                    saved.setId(10L);
                    return saved;
                });
        when(chequeRepository.findEnrichedById(10L, ORG)).thenReturn(Optional.of(row(10L, "PAYMENT", "PENDING")));

        PdcDto.ChequeResponse response = pdcService.createPayment(paymentRequest("200.00"));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.bankAccountName()).isEqualTo("HDFC Current");

        ArgumentCaptor<PdcCheque> captor = ArgumentCaptor.forClass(PdcCheque.class);
        verify(chequeRepository).insert(captor.capture());
        assertThat(captor.getValue().getDirection()).isEqualTo("PAYMENT");
        assertThat(captor.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(captor.getValue().getVersion()).isZero();
        assertThat(captor.getValue().getResubmissionOfId()).isNull();
    }

    @Test
    void createReceiptIsNeverLimitedByDayLimits() {
        when(chequeRepository.insert(any(PdcCheque.class)))
                .thenAnswer(invocation -> {
                    PdcCheque saved = invocation.getArgument(0);
                    saved.setId(11L);
                    return saved;
                });
        when(chequeRepository.findEnrichedById(11L, ORG)).thenReturn(Optional.of(row(11L, "RECEIPT", "PENDING")));

        pdcService.createReceipt(paymentRequest("500.00"));

        verify(dayLimitRepository, never()).find(anyLong(), any());
        verify(chequeRepository, never()).sumOpenPayments(anyLong(), any(), any());

        ArgumentCaptor<PdcCheque> captor = ArgumentCaptor.forClass(PdcCheque.class);
        verify(chequeRepository).insert(captor.capture());
        assertThat(captor.getValue().getDirection()).isEqualTo("RECEIPT");
    }

    @Test
    void clearingReceiptDebitsBankAndCreditsCounterLedger() {
        PdcCheque cheque = cheque(20L, "RECEIPT", "PENDING", "500.00");
        when(chequeRepository.findById(20L, ORG)).thenReturn(Optional.of(cheque));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(99L);
        when(chequeRepository.updateStatus(eq(20L), eq(ORG), eq("CLEARED"), anyString(), eq(99L),
                any(OffsetDateTime.class), eq(USER), eq(0L)))
                .thenReturn(Optional.of(cheque));
        when(chequeRepository.findEnrichedById(20L, ORG)).thenReturn(Optional.of(row(20L, "RECEIPT", "CLEARED")));

        PdcDto.ChequeResponse response = pdcService.clear(20L, new PdcDto.ClearRequest("CLEARED", null, 0L));

        assertThat(response.status()).isEqualTo("CLEARED");

        ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
        verify(ledgerPostingContract).postBalancedEntry(captor.capture());
        LedgerPostingContract.LedgerPostingCommand command = captor.getValue();
        assertThat(command.organizationId()).isEqualTo(ORG);
        assertThat(command.sourceType()).isEqualTo("PDC_RECEIPT_CLEARED");
        assertThat(command.sourceId()).isEqualTo(20L);
        assertThat(command.entryDate()).isEqualTo(LocalDate.now());
        assertThat(command.lines()).hasSize(2);
        // RECEIPT clearing: debit bank, credit counter ledger
        assertThat(command.lines().get(0).accountId()).isEqualTo(5L);
        assertThat(command.lines().get(0).debit()).isEqualByComparingTo("500.00");
        assertThat(command.lines().get(0).credit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(1).accountId()).isEqualTo(6L);
        assertThat(command.lines().get(1).debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(1).credit()).isEqualByComparingTo("500.00");
        assertThat(command.lines().get(0).partyId()).isEqualTo(8L);
    }

    @Test
    void clearingPaymentCreditsBankAndDebitsCounterLedger() {
        PdcCheque cheque = cheque(21L, "PAYMENT", "PENDING", "750.00");
        when(chequeRepository.findById(21L, ORG)).thenReturn(Optional.of(cheque));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(100L);
        when(chequeRepository.updateStatus(eq(21L), eq(ORG), eq("CLEARED"), anyString(), eq(100L),
                any(OffsetDateTime.class), eq(USER), eq(0L)))
                .thenReturn(Optional.of(cheque));
        when(chequeRepository.findEnrichedById(21L, ORG)).thenReturn(Optional.of(row(21L, "PAYMENT", "CLEARED")));

        pdcService.clear(21L, new PdcDto.ClearRequest("CLEARED", "settled on maturity", 0L));

        ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
        verify(ledgerPostingContract).postBalancedEntry(captor.capture());
        LedgerPostingContract.LedgerPostingCommand command = captor.getValue();
        assertThat(command.sourceType()).isEqualTo("PDC_PAYMENT_CLEARED");
        assertThat(command.narration()).contains("settled on maturity");
        // PAYMENT clearing: credit bank, debit counter ledger
        assertThat(command.lines().get(0).accountId()).isEqualTo(5L);
        assertThat(command.lines().get(0).debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(0).credit()).isEqualByComparingTo("750.00");
        assertThat(command.lines().get(1).accountId()).isEqualTo(6L);
        assertThat(command.lines().get(1).debit()).isEqualByComparingTo("750.00");
        assertThat(command.lines().get(1).credit()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void bouncingReceiptReversesTheBankSide() {
        PdcCheque cheque = cheque(22L, "RECEIPT", "PENDING", "500.00");
        when(chequeRepository.findById(22L, ORG)).thenReturn(Optional.of(cheque));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(101L);
        when(chequeRepository.updateStatus(eq(22L), eq(ORG), eq("BOUNCED"), anyString(), eq(101L),
                isNull(), eq(USER), eq(0L)))
                .thenReturn(Optional.of(cheque));
        when(chequeRepository.findEnrichedById(22L, ORG)).thenReturn(Optional.of(row(22L, "RECEIPT", "BOUNCED")));

        pdcService.clear(22L, new PdcDto.ClearRequest("BOUNCED", "insufficient funds", 0L));

        ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
        verify(ledgerPostingContract).postBalancedEntry(captor.capture());
        LedgerPostingContract.LedgerPostingCommand command = captor.getValue();
        assertThat(command.sourceType()).isEqualTo("PDC_RECEIPT_BOUNCE");
        // RECEIPT bounce reversal: credit bank, debit counter ledger
        assertThat(command.lines().get(0).accountId()).isEqualTo(5L);
        assertThat(command.lines().get(0).debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(0).credit()).isEqualByComparingTo("500.00");
        assertThat(command.lines().get(1).accountId()).isEqualTo(6L);
        assertThat(command.lines().get(1).debit()).isEqualByComparingTo("500.00");
        assertThat(command.lines().get(1).credit()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void notClearedChangesStatusWithoutPosting() {
        PdcCheque cheque = cheque(23L, "RECEIPT", "PENDING", "500.00");
        when(chequeRepository.findById(23L, ORG)).thenReturn(Optional.of(cheque));
        when(chequeRepository.updateStatus(eq(23L), eq(ORG), eq("NOT_CLEARED"), anyString(),
                isNull(), isNull(), eq(USER), eq(0L)))
                .thenReturn(Optional.of(cheque));
        when(chequeRepository.findEnrichedById(23L, ORG)).thenReturn(Optional.of(row(23L, "RECEIPT", "NOT_CLEARED")));

        pdcService.clear(23L, new PdcDto.ClearRequest("NOT_CLEARED", null, 0L));

        verify(ledgerPostingContract, never()).postBalancedEntry(any());
    }

    @Test
    void clearingAnAlreadyClearedChequeIsRejected() {
        PdcCheque cleared = cheque(24L, "RECEIPT", "CLEARED", "500.00");
        when(chequeRepository.findById(24L, ORG)).thenReturn(Optional.of(cleared));

        assertThatThrownBy(() -> pdcService.clear(24L, new PdcDto.ClearRequest("CLEARED", null, 0L)))
                .isInstanceOf(PdcExceptions.InvalidState.class)
                .hasMessageContaining("CLEARED");

        verify(ledgerPostingContract, never()).postBalancedEntry(any());
        verify(chequeRepository, never()).updateStatus(anyLong(), anyLong(), anyString(), anyString(),
                any(), any(), anyLong(), anyLong());
    }

    @Test
    void clearWithStaleVersionIsAConflict() {
        PdcCheque cheque = cheque(25L, "RECEIPT", "PENDING", "500.00");
        when(chequeRepository.findById(25L, ORG)).thenReturn(Optional.of(cheque));
        when(chequeRepository.updateStatus(eq(25L), eq(ORG), eq("CLEARED"), anyString(), eq(99L),
                any(OffsetDateTime.class), eq(USER), eq(3L)))
                .thenReturn(Optional.empty());
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(99L);

        assertThatThrownBy(() -> pdcService.clear(25L, new PdcDto.ClearRequest("CLEARED", null, 3L)))
                .isInstanceOf(PdcExceptions.VersionConflict.class);
    }

    @Test
    void editingOnlyAllowedWhilePending() {
        PdcCheque cleared = cheque(26L, "PAYMENT", "CLEARED", "500.00");
        when(chequeRepository.findById(26L, ORG)).thenReturn(Optional.of(cleared));

        assertThatThrownBy(() -> pdcService.updatePayment(26L, updateRequest("500.00")))
                .isInstanceOf(PdcExceptions.InvalidState.class)
                .hasMessageContaining("PENDING");

        verify(chequeRepository, never()).updateDetails(any(PdcCheque.class), anyLong());
    }

    @Test
    void editingPaymentRechecksDayLimitAgainstTheDelta() {
        PdcCheque cheque = cheque(27L, "PAYMENT", "PENDING", "200.00");
        when(chequeRepository.findById(27L, ORG)).thenReturn(Optional.of(cheque));
        when(dayLimitRepository.find(ORG, POST_DATE)).thenReturn(Optional.of(dayLimit(POST_DATE, "1000.00")));
        // Exclude the cheque itself: the edit is judged on the new amount, not amount + old amount.
        when(chequeRepository.sumOpenPayments(ORG, POST_DATE, 27L)).thenReturn(new BigDecimal("900.00"));

        assertThatThrownBy(() -> pdcService.updatePayment(27L, updateRequest("500.00")))
                .isInstanceOf(PdcExceptions.LimitExceeded.class);

        verify(chequeRepository, never()).updateDetails(any(PdcCheque.class), anyLong());
    }

    @Test
    void resubmissionOnlyAllowedFromBounced() {
        PdcCheque pending = cheque(28L, "RECEIPT", "PENDING", "500.00");
        when(chequeRepository.findById(28L, ORG)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> pdcService.resubmit(28L, null))
                .isInstanceOf(PdcExceptions.InvalidState.class)
                .hasMessageContaining("BOUNCED");

        verify(chequeRepository, never()).insert(any(PdcCheque.class));
    }

    @Test
    void resubmittingBouncedChequeCreatesLinkedPendingCheque() {
        PdcCheque bounced = cheque(29L, "PAYMENT", "BOUNCED", "500.00");
        when(chequeRepository.findById(29L, ORG)).thenReturn(Optional.of(bounced));
        when(chequeRepository.insert(any(PdcCheque.class)))
                .thenAnswer(invocation -> {
                    PdcCheque saved = invocation.getArgument(0);
                    saved.setId(30L);
                    return saved;
                });
        when(chequeRepository.findEnrichedById(30L, ORG)).thenReturn(Optional.of(row(30L, "PAYMENT", "PENDING")));

        LocalDate newPostDate = LocalDate.now().plusDays(5);
        PdcDto.ChequeResponse response = pdcService.resubmit(29L, new PdcDto.ResubmitRequest(newPostDate, null));

        assertThat(response.id()).isEqualTo(30L);

        ArgumentCaptor<PdcCheque> captor = ArgumentCaptor.forClass(PdcCheque.class);
        verify(chequeRepository).insert(captor.capture());
        PdcCheque resubmission = captor.getValue();
        assertThat(resubmission.getId()).isEqualTo(30L);
        assertThat(resubmission.getStatus()).isEqualTo("PENDING");
        assertThat(resubmission.getResubmissionOfId()).isEqualTo(29L);
        assertThat(resubmission.getPostDate()).isEqualTo(newPostDate);
        assertThat(resubmission.getChequeNo()).isEqualTo("CH-1");
        assertThat(resubmission.getAmount()).isEqualByComparingTo("500.00");
        // original bounced cheque is left untouched (link is one-way by id)
        verify(chequeRepository, never()).updateStatus(anyLong(), anyLong(), anyString(), anyString(),
                any(), any(), anyLong(), anyLong());
    }

    @Test
    void resubmittingBouncedPaymentEnforcesDayLimit() {
        PdcCheque bounced = cheque(31L, "PAYMENT", "BOUNCED", "500.00");
        when(chequeRepository.findById(31L, ORG)).thenReturn(Optional.of(bounced));
        when(dayLimitRepository.find(ORG, POST_DATE)).thenReturn(Optional.of(dayLimit(POST_DATE, "400.00")));
        when(chequeRepository.sumOpenPayments(ORG, POST_DATE, null)).thenReturn(BigDecimal.ZERO);

        assertThatThrownBy(() -> pdcService.resubmit(31L, new PdcDto.ResubmitRequest(POST_DATE, null)))
                .isInstanceOf(PdcExceptions.LimitExceeded.class);

        verify(chequeRepository, never()).insert(any(PdcCheque.class));
    }

    // ------------------------------------------------------------------ helpers

    private PdcDto.ChequeRequest paymentRequest(String amount) {
        return new PdcDto.ChequeRequest(
                "CH-1", 5L, 6L, 8L, new BigDecimal(amount), CHEQUE_DATE, POST_DATE, "BILL-9");
    }

    private PdcDto.ChequeUpdateRequest updateRequest(String amount) {
        return new PdcDto.ChequeUpdateRequest(
                "CH-1", 5L, 6L, 8L, new BigDecimal(amount), CHEQUE_DATE, POST_DATE, "BILL-9", 0L);
    }

    private PdcCheque cheque(Long id, String direction, String status, String amount) {
        return new PdcCheque(
                id, ORG, direction, "CH-1", 5L, 6L, 8L, new BigDecimal(amount),
                CHEQUE_DATE, POST_DATE, status, "BILL-9", null, null, null, null,
                0L, USER, USER, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private PdcChequeRepository.ChequeRow row(Long id, String direction, String status) {
        return new PdcChequeRepository.ChequeRow(
                id, ORG, direction, "CH-1", 5L, "HDFC Current", 6L, "Accounts Receivable",
                8L, "Acme Traders", new BigDecimal("500.00"), CHEQUE_DATE, POST_DATE, status,
                "BILL-9", null, null, null, 77L, 0L, USER, USER,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

    private PdcDayLimit dayLimit(LocalDate date, String maxTotal) {
        return new PdcDayLimit(1L, ORG, date, new BigDecimal(maxTotal),
                USER, USER, OffsetDateTime.now(), OffsetDateTime.now());
    }
}
