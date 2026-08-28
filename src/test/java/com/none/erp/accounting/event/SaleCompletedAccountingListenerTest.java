package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.SaleLedgerPostingService;
import com.none.erp.sale.event.SaleCompletedEvent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SaleCompletedAccountingListenerTest {

    private final SaleLedgerPostingService postingService = mock(SaleLedgerPostingService.class);
    private final SaleCompletedAccountingListener listener = new SaleCompletedAccountingListener(postingService);

    private static SaleCompletedEvent event() {
        return new SaleCompletedEvent(90L, "SL-1", 42L, 100L, 55L, LocalDate.of(2026, 8, 22), "INR",
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("18.00"), new BigDecimal("118.00"),
                List.of(), OffsetDateTime.now());
    }

    @Test
    void delegatesPostingToTheAccountingModuleService() {
        SaleCompletedEvent event = event();

        listener.on(event);

        verify(postingService).post(event);
    }

    @Test
    void surfacesPostingFailuresRatherThanSwallowingThem() {
        SaleCompletedEvent event = event();
        doThrow(new IllegalStateException("Receivable account mapping is invalid"))
                .when(postingService).post(event);

        assertThatThrownBy(() -> listener.on(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Receivable account mapping is invalid");
    }
}
