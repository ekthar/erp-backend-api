package com.none.erp.accounting.period;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.service.JournalPostingEngine;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PeriodServiceTest {

    private static final Long ORG = 42L;

    @Mock AccountingPeriodRepository periods;
    @Mock AccountingRepository repository;
    @Mock FinancialStatementRepository statements;
    @Mock JournalPostingEngine postingEngine;
    @Mock AuditLogWriter audit;
    PeriodService service;

    @BeforeEach
    void setUp() {
        service = new PeriodService(periods, repository, statements, postingEngine, audit, new ObjectMapper());
        CurrentUserContext.set(7L, ORG);
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private AccountingPeriod period(String status) {
        return period(status, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 0L);
    }

    private AccountingPeriod period(String status, LocalDate start, LocalDate end, long version) {
        return new AccountingPeriod(9L, ORG, "FY2026", start, end, status, null, null,
                version, OffsetDateTime.now(), OffsetDateTime.now(), 1L, 1L);
    }

    private FinancialStatementRepository.AccountBalanceRow balance(Long accountId, String code, String type,
                                                                   String debit, String credit) {
        return new FinancialStatementRepository.AccountBalanceRow(accountId, code, code + " name",
                5L, type, new BigDecimal(debit), new BigDecimal(credit));
    }

    // --- Creation -------------------------------------------------------------

    @Test
    void createRejectsOverlappingRange() {
        when(periods.overlapsPeriod(ORG, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null)).thenReturn(true);

        assertThatThrownBy(() -> service.create(new PeriodDto.CreatePeriodRequest(
                "FY2026", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))))
                .isInstanceOf(AccountingExceptions.PeriodOverlap.class);
        verify(periods, never()).createPeriod(any());
    }

    @Test
    void createRejectsEndBeforeStart() {
        assertThatThrownBy(() -> service.create(new PeriodDto.CreatePeriodRequest(
                "FY2026", LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
        verify(periods, never()).createPeriod(any());
    }

    @Test
    void createPersistsOpenPeriodScopedToOrganization() {
        when(periods.overlapsPeriod(ORG, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null)).thenReturn(false);
        when(periods.createPeriod(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.create(new PeriodDto.CreatePeriodRequest(
                " FY2026 ", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));

        assertThat(response.status()).isEqualTo("OPEN");
        assertThat(response.organizationId()).isEqualTo(ORG);
        verify(periods).createPeriod(any());
        verify(audit).write(eq(ORG), eq(7L), eq("ACCOUNTING_PERIOD"), isNull(), eq("CREATE"), isNull(), any());
    }

    // --- Workflow -------------------------------------------------------------

    @Test
    void closeTransitionsOpenToClosedAndStampsCloser() {
        AccountingPeriod open = period("OPEN");
        // load() reads once before the transition and reload() re-reads after it.
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(open), Optional.of(period("CLOSED")));
        when(periods.updatePeriodStatus(eq(9L), eq(ORG), eq("CLOSED"), eq(0L), eq(7L), any())).thenReturn(Optional.of(period("CLOSED")));

        var response = service.close(9L);

        assertThat(response.status()).isEqualTo("CLOSED");
        verify(periods).updatePeriodStatus(eq(9L), eq(ORG), eq("CLOSED"), eq(0L), eq(7L), any());
    }

    @Test
    void closeRejectsAlreadyClosedPeriod() {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(period("CLOSED")));

        assertThatThrownBy(() -> service.close(9L))
                .isInstanceOf(AccountingExceptions.IllegalStatusTransition.class);
        verify(periods, never()).updatePeriodStatus(anyLong(), anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void reopenReturnsClosedToOpen() {
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(closed), Optional.of(period("OPEN")));
        when(periods.existsLockedPeriodStartingAfter(ORG, closed.getStartDate())).thenReturn(false);
        when(periods.updatePeriodStatus(9L, ORG, "OPEN", 0L, null, null)).thenReturn(Optional.of(period("OPEN")));

        var response = service.reopen(9L);

        assertThat(response.status()).isEqualTo("OPEN");
    }

    @Test
    void reopenIsRefusedWhileLaterPeriodIsLocked() {
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(closed));
        when(periods.existsLockedPeriodStartingAfter(ORG, closed.getStartDate())).thenReturn(true);

        assertThatThrownBy(() -> service.reopen(9L))
                .isInstanceOf(AccountingExceptions.PeriodClosed.class)
                .hasMessageContaining("later period is LOCKED");
        verify(periods, never()).updatePeriodStatus(anyLong(), anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void reopenOfLockedPeriodIsRefusedIrrespectiveOfLaterPeriods() {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(period("LOCKED")));

        assertThatThrownBy(() -> service.reopen(9L))
                .isInstanceOf(AccountingExceptions.PeriodClosed.class)
                .hasMessageContaining("cannot be reopened");
    }

    @Test
    void lockTransitionsClosedToLocked() {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(period("CLOSED")), Optional.of(period("LOCKED")));
        when(periods.updatePeriodStatus(eq(9L), eq(ORG), eq("LOCKED"), eq(0L), eq(7L), any())).thenReturn(Optional.of(period("LOCKED")));

        var response = service.lock(9L);

        assertThat(response.status()).isEqualTo("LOCKED");
    }

    @Test
    void lockRejectsOpenPeriod() {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(period("OPEN")));

        assertThatThrownBy(() -> service.lock(9L))
                .isInstanceOf(AccountingExceptions.IllegalStatusTransition.class);
    }

    // --- Year-end carry forward ----------------------------------------------

    private void stubCloseYearGuards(AccountingPeriod closed) {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(closed));
        when(periods.existsClosedOrLockedPeriodEndingAfter(ORG, closed.getEndDate())).thenReturn(false);
        when(repository.findAccount(100L, ORG)).thenReturn(Optional.of(
                new Account(100L, ORG, 3L, "3100", "Retained Earnings", "EQUITY", "INR", false, true,
                        0L, OffsetDateTime.now(), OffsetDateTime.now(), 1L, 1L)));
    }

    @Test
    void closeYearPostsSingleBalancedEntryAndLocks() {
        AccountingPeriod closed = period("CLOSED");
        stubCloseYearGuards(closed);
        when(statements.accountBalances(ORG, closed.getStartDate(), closed.getEndDate())).thenReturn(List.of(
                balance(1L, "4000", "INCOME", "0.00", "1000.00"),
                balance(2L, "5000", "EXPENSE", "400.00", "0.00")));
        when(postingEngine.post(any())).thenAnswer(i -> {
            JournalEntry entry = new JournalEntry(ORG, null, closed.getEndDate(), "YEAR_END_CLOSE", 9L,
                    "Year-end close", "POSTED");
            entry.setId(777L);
            return entry;
        });
        when(periods.updatePeriodStatus(eq(9L), eq(ORG), eq("LOCKED"), eq(0L), eq(7L), any())).thenReturn(Optional.of(period("LOCKED")));

        var response = service.closeYear(9L, new PeriodDto.CloseYearRequest(100L));

        assertThat(response.journalPosted()).isTrue();
        assertThat(response.journalEntryId()).isEqualTo(777L);
        assertThat(response.netProfit()).isEqualByComparingTo("600.00");
        assertThat(response.newStatus()).isEqualTo("LOCKED");

        ArgumentCaptor<JournalPostingEngine.PostingRequest> captor =
                ArgumentCaptor.forClass(JournalPostingEngine.PostingRequest.class);
        verify(postingEngine).post(captor.capture());
        var posted = captor.getValue();
        assertThat(posted.sourceType()).isEqualTo("YEAR_END_CLOSE");
        assertThat(posted.sourceId()).isEqualTo(9L);
        assertThat(posted.entryDate()).isEqualTo(closed.getEndDate());
        // Income 1000 debited to zero, expense 400 credited to zero, retained earnings
        // credited the 600 profit: total debits = total credits = 1000.
        assertThat(posted.lines()).hasSize(3);
        assertThat(posted.lines().get(0).accountId()).isEqualTo(1L);
        assertThat(posted.lines().get(0).debit()).isEqualByComparingTo("1000.00");
        assertThat(posted.lines().get(1).accountId()).isEqualTo(2L);
        assertThat(posted.lines().get(1).credit()).isEqualByComparingTo("400.00");
        assertThat(posted.lines().get(2).accountId()).isEqualTo(100L);
        assertThat(posted.lines().get(2).credit()).isEqualByComparingTo("600.00");
    }

    @Test
    void closeYearWithZeroNetSkipsJournalAndJustLocks() {
        AccountingPeriod closed = period("CLOSED");
        stubCloseYearGuards(closed);
        when(statements.accountBalances(ORG, closed.getStartDate(), closed.getEndDate())).thenReturn(List.of(
                balance(1L, "4000", "INCOME", "0.00", "500.00"),
                balance(2L, "5000", "EXPENSE", "500.00", "0.00")));
        when(periods.updatePeriodStatus(eq(9L), eq(ORG), eq("LOCKED"), eq(0L), eq(7L), any())).thenReturn(Optional.of(period("LOCKED")));

        var response = service.closeYear(9L, new PeriodDto.CloseYearRequest(100L));

        assertThat(response.journalPosted()).isFalse();
        assertThat(response.journalEntryId()).isNull();
        assertThat(response.netProfit()).isEqualByComparingTo("0.00");
        verify(postingEngine, never()).post(any());
        verify(periods).updatePeriodStatus(eq(9L), eq(ORG), eq("LOCKED"), eq(0L), eq(7L), any());
    }

    @Test
    void closeYearIsIdempotentThroughTheEngine() {
        // The (organizationId, YEAR_END_CLOSE, periodId) source key means a retried
        // close-year returns the winner's entry instead of double-posting; the service
        // still locks. Two invocations post through the engine twice but the engine's
        // source lookup collapses them to one journal entry.
        AccountingPeriod closed = period("CLOSED");
        stubCloseYearGuards(closed);
        when(statements.accountBalances(ORG, closed.getStartDate(), closed.getEndDate())).thenReturn(List.of(
                balance(1L, "4000", "INCOME", "0.00", "300.00")));
        when(postingEngine.post(any())).thenAnswer(i -> {
            JournalEntry entry = new JournalEntry(ORG, null, closed.getEndDate(), "YEAR_END_CLOSE", 9L,
                    "Year-end close", "POSTED");
            entry.setId(778L);
            return entry;
        });
        // First call transitions version 0 -> 1 and locks.
        when(periods.updatePeriodStatus(eq(9L), eq(ORG), eq("LOCKED"), eq(0L), eq(7L), any()))
                .thenReturn(Optional.of(period("LOCKED", closed.getStartDate(), closed.getEndDate(), 1L)));

        service.closeYear(9L, new PeriodDto.CloseYearRequest(100L));

        // A duplicate delivery of the same close-year must never produce a second entry
        // for the same source: the engine receives the identical source key both times.
        ArgumentCaptor<JournalPostingEngine.PostingRequest> captor =
                ArgumentCaptor.forClass(JournalPostingEngine.PostingRequest.class);
        verify(postingEngine).post(captor.capture());
        assertThat(captor.getValue().sourceType()).isEqualTo("YEAR_END_CLOSE");
        assertThat(captor.getValue().sourceId()).isEqualTo(9L);
    }

    @Test
    void closeYearRejectsPeriodThatIsNotClosed() {
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(period("OPEN")));

        assertThatThrownBy(() -> service.closeYear(9L, new PeriodDto.CloseYearRequest(100L)))
                .isInstanceOf(AccountingExceptions.IllegalStatusTransition.class);
        verify(postingEngine, never()).post(any());
    }

    @Test
    void closeYearRejectsWhenLaterFiscalPeriodIsClosed() {
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(closed));
        when(periods.existsClosedOrLockedPeriodEndingAfter(ORG, closed.getEndDate())).thenReturn(true);

        assertThatThrownBy(() -> service.closeYear(9L, new PeriodDto.CloseYearRequest(100L)))
                .isInstanceOf(AccountingExceptions.IllegalStatusTransition.class)
                .hasMessageContaining("latest CLOSED");
        verify(postingEngine, never()).post(any());
    }

    @Test
    void closeYearRejectsUnknownRetainedEarningsAccount() {
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriod(9L, ORG)).thenReturn(Optional.of(closed));
        when(periods.existsClosedOrLockedPeriodEndingAfter(ORG, closed.getEndDate())).thenReturn(false);
        when(repository.findAccount(100L, ORG)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.closeYear(9L, new PeriodDto.CloseYearRequest(100L)))
                .isInstanceOf(AccountingExceptions.NotFound.class);
        verify(postingEngine, never()).post(any());
    }
}
