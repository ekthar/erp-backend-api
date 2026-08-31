package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.repository.SalePostingRepository;
import com.none.erp.sale.event.SaleCompletedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for the early-return guards of the accounting ledger posting: mapping lookup and the
 * idempotency guard. Full balanced-entry insertion is exercised end-to-end by the CI integration suite
 * against a real Postgres.
 */
@ExtendWith(MockitoExtension.class)
class SaleLedgerPostingServiceTest {

    @Mock
    SalePostingRepository salePostingRepository;

    private static SaleCompletedEvent event() {
        return new SaleCompletedEvent(90L, "SL-1", 42L, 100L, 55L, LocalDate.of(2026, 8, 22), "INR",
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("18.00"), new BigDecimal("118.00"),
                List.of(), OffsetDateTime.now());
    }

    private SaleLedgerPostingService service() {
        return new SaleLedgerPostingService(salePostingRepository);
    }

    @Test
    void noOpsWhenNoLedgerMappingExistsForOrganization() {
        when(salePostingRepository.findLedgerMapping(42L)).thenReturn(Optional.empty());

        service().post(event());

        verify(salePostingRepository, never()).insertJournalEntry(any());
        verify(salePostingRepository, never()).insertJournalLine(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void isIdempotentWhenSaleWasAlreadyPosted() {
        when(salePostingRepository.findLedgerMapping(42L)).thenReturn(Optional.of(
                new SalePostingRepository.SaleLedgerMapping(1L, 2L, 3L)));
        when(salePostingRepository.existsPostedEntryForSale(42L, 90L)).thenReturn(true);

        service().post(event());

        verify(salePostingRepository, never()).insertJournalEntry(any());
        verify(salePostingRepository, never()).insertJournalLine(anyLong(), anyLong(), any(), any(), any());
    }
}
