package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JournalPostingEngineTest {

    @Mock AccountingRepository repository;
    @Mock AccountingPeriodRepository periods;
    @InjectMocks JournalPostingEngine engine;

    private JournalPostingEngine.PostingRequest request(List<JournalPostingEngine.PostingLine> lines, Long sourceId) {
        return new JournalPostingEngine.PostingRequest(42L, null, LocalDate.of(2026, 1, 1),
                "MANUAL", sourceId, "Test", lines);
    }

    private JournalPostingEngine.PostingLine line(Long accountId, String debit, String credit) {
        return new JournalPostingEngine.PostingLine(accountId,
                debit == null ? null : new BigDecimal(debit),
                credit == null ? null : new BigDecimal(credit), null, null, null, null);
    }

    /** No period configured over the entry date: posting proceeds (locking is opt-in). */
    private void noPeriodCoversEntryDate() {
        lenient().when(periods.findPeriodCovering(eq(42L), any())).thenReturn(Optional.empty());
    }

    private AccountingPeriod period(String status) {
        return new AccountingPeriod(9L, 42L, "2026-01", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), status, null, null, 0L, null, null, null, null);
    }

    @Test
    void balancedEntryIsPersisted() {
        noPeriodCoversEntryDate();
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        when(repository.saveJournalEntry(any())).thenAnswer(i -> {
            JournalEntry e = i.getArgument(0);
            e.setId(500L);
            return e;
        });
        var result = engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null));
        assertThat(result.getId()).isEqualTo(500L);
        assertThat(result.getStatus()).isEqualTo("POSTED");
        verify(repository).saveJournalEntry(any());
    }

    @Test
    void unbalancedEntryIsRejected() {
        noPeriodCoversEntryDate();
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "90.00")), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void lineWithBothDebitAndCreditIsRejected() {
        noPeriodCoversEntryDate();
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", "100.00"), line(2L, null, "100.00")), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void fewerThanTwoLinesIsRejected() {
        noPeriodCoversEntryDate();
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null)), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void inactiveOrForeignAccountIsRejected() {
        noPeriodCoversEntryDate();
        when(repository.accountIsActive(eq(1L), eq(42L))).thenReturn(false);
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null)))
                .isInstanceOf(AccountingExceptions.InactiveAccount.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void idempotentSourceReturnsExistingPostedEntryWithoutReposting() {
        JournalEntry existing = new JournalEntry(42L, null, LocalDate.of(2026, 1, 1), "SALE", 7L, "Sale 7", "POSTED");
        existing.setId(999L);
        when(repository.findPostedSourceEntry(42L, "SALE", 7L)).thenReturn(Optional.of(existing));

        JournalPostingEngine.PostingRequest req = new JournalPostingEngine.PostingRequest(42L, null,
                LocalDate.of(2026, 1, 1), "SALE", 7L, "Sale 7",
                List.of(line(1L, "100.00", null), line(2L, null, "100.00")));
        var result = engine.post(req);

        assertThat(result.getId()).isEqualTo(999L);
        verify(repository, never()).saveJournalEntry(any());
        verify(repository, never()).accountIsActive(anyLong(), anyLong());
        // Idempotent replays bypass the period guard: a re-delivery after the period was
        // closed must still converge on the already-posted entry.
        verify(periods, never()).findPeriodCovering(anyLong(), any());
    }

    @Test
    void nonPostedSourceEntryDoesNotSuppressRealPosting() {
        // A DRAFT (or REVERSED) entry for the same source must NOT short-circuit posting:
        // findPostedSourceEntry is status-scoped, so it returns empty and a genuine POSTED
        // entry is created.
        noPeriodCoversEntryDate();
        when(repository.findPostedSourceEntry(42L, "SALE", 7L)).thenReturn(Optional.empty());
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        when(repository.saveJournalEntry(any())).thenAnswer(i -> {
            JournalEntry e = i.getArgument(0);
            e.setId(600L);
            return e;
        });

        JournalPostingEngine.PostingRequest req = new JournalPostingEngine.PostingRequest(42L, null,
                LocalDate.of(2026, 1, 1), "SALE", 7L, "Sale 7",
                List.of(line(1L, "100.00", null), line(2L, null, "100.00")));
        var result = engine.post(req);

        assertThat(result.getId()).isEqualTo(600L);
        assertThat(result.getStatus()).isEqualTo("POSTED");
        verify(repository).saveJournalEntry(any());
    }

    // --- Period guard ---------------------------------------------------------

    @Test
    void postingIntoOpenPeriodIsAllowed() {
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(period("OPEN")));
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        when(repository.saveJournalEntry(any())).thenAnswer(i -> {
            JournalEntry e = i.getArgument(0);
            e.setId(501L);
            return e;
        });

        var result = engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null));

        assertThat(result.getId()).isEqualTo(501L);
        verify(repository).saveJournalEntry(any());
    }

    @Test
    void postingIntoClosedPeriodIsRejected() {
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(period("CLOSED")));

        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null)))
                .isInstanceOf(AccountingExceptions.PeriodClosed.class)
                .hasMessageContaining("CLOSED");
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void postingIntoLockedPeriodIsRejectedWithStrongerMessage() {
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(period("LOCKED")));

        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null)))
                .isInstanceOf(AccountingExceptions.PeriodClosed.class)
                .hasMessageContaining("LOCKED")
                .hasMessageContaining("permanently");
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void postingWithNoCoveringPeriodIsAllowed() {
        // Documented: period locking is opt-in; orgs without period rows post normally.
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 1))).thenReturn(Optional.empty());
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        when(repository.saveJournalEntry(any())).thenAnswer(i -> {
            JournalEntry e = i.getArgument(0);
            e.setId(502L);
            return e;
        });

        var result = engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "100.00")), null));

        assertThat(result.getId()).isEqualTo(502L);
        verify(repository).saveJournalEntry(any());
    }

    @Test
    void yearEndCloseEntryIsAllowedIntoItsOwnClosedPeriod() {
        // The carry-forward must be able to post into the very period it closes; any other
        // source type (or a YEAR_END_CLOSE for a different source) stays blocked.
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 31))).thenReturn(Optional.of(closed));
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        when(repository.saveJournalEntry(any())).thenAnswer(i -> {
            JournalEntry e = i.getArgument(0);
            e.setId(503L);
            return e;
        });

        JournalPostingEngine.PostingRequest carryForward = new JournalPostingEngine.PostingRequest(42L, null,
                LocalDate.of(2026, 1, 31), JournalPostingEngine.SOURCE_YEAR_END_CLOSE, closed.getId(), "Year-end",
                List.of(line(1L, "100.00", null), line(2L, null, "100.00")));

        var result = engine.post(carryForward);

        assertThat(result.getId()).isEqualTo(503L);
        verify(repository).saveJournalEntry(any());
    }

    @Test
    void yearEndCloseForADifferentPeriodIsStillRejected() {
        // A YEAR_END_CLOSE source pointing at another period is not the covering period's own
        // closing entry: the CLOSED guard applies.
        AccountingPeriod closed = period("CLOSED");
        when(periods.findPeriodCovering(42L, LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(closed));

        JournalPostingEngine.PostingRequest foreign = new JournalPostingEngine.PostingRequest(42L, null,
                LocalDate.of(2026, 1, 1), JournalPostingEngine.SOURCE_YEAR_END_CLOSE, 999L, "Year-end",
                List.of(line(1L, "100.00", null), line(2L, null, "100.00")));

        assertThatThrownBy(() -> engine.post(foreign))
                .isInstanceOf(AccountingExceptions.PeriodClosed.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void retryOfYearEndCloseAfterPeriodIsLockedStillConvergesOnIdempotentWinner() {
        // The engine checks idempotency BEFORE the guard, so a retried close-year after the
        // period got LOCKED returns the existing winner instead of failing.
        JournalEntry existing = new JournalEntry(42L, null, LocalDate.of(2026, 1, 31),
                JournalPostingEngine.SOURCE_YEAR_END_CLOSE, 9L, "Year-end close", "POSTED");
        existing.setId(777L);
        when(repository.findPostedSourceEntry(42L, JournalPostingEngine.SOURCE_YEAR_END_CLOSE, 9L))
                .thenReturn(Optional.of(existing));

        var result = engine.post(new JournalPostingEngine.PostingRequest(42L, null,
                LocalDate.of(2026, 1, 31), JournalPostingEngine.SOURCE_YEAR_END_CLOSE, 9L, "Year-end close",
                List.of(line(1L, "100.00", null), line(2L, null, "100.00"))));

        assertThat(result.getId()).isEqualTo(777L);
        verify(periods, never()).findPeriodCovering(anyLong(), any());
    }
}
