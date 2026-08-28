package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.JournalEntry;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JournalPostingEngineTest {

    @Mock AccountingRepository repository;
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

    @Test
    void balancedEntryIsPersisted() {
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
        when(repository.accountIsActive(anyLong(), eq(42L))).thenReturn(true);
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null), line(2L, null, "90.00")), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void lineWithBothDebitAndCreditIsRejected() {
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", "100.00"), line(2L, null, "100.00")), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void fewerThanTwoLinesIsRejected() {
        assertThatThrownBy(() -> engine.post(request(List.of(line(1L, "100.00", null)), null)))
                .isInstanceOf(AccountingExceptions.UnbalancedEntry.class);
        verify(repository, never()).saveJournalEntry(any());
    }

    @Test
    void inactiveOrForeignAccountIsRejected() {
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
    }

    @Test
    void nonPostedSourceEntryDoesNotSuppressRealPosting() {
        // A DRAFT (or REVERSED) entry for the same source must NOT short-circuit posting:
        // findPostedSourceEntry is status-scoped, so it returns empty and a genuine POSTED
        // entry is created.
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
}
