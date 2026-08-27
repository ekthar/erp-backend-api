package com.none.erp.purchasing.application.service;

import com.none.erp.purchasing.domain.repository.PurchasingExportRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchasingExcelExportServiceTest {
    @Mock PurchasingExportRepository repository;

    private PurchasingExcelExportService service;

    @BeforeEach
    void setUp() {
        service = new PurchasingExcelExportService(repository);
        CurrentUserContext.set(7L, 42L, List.of("PURCHASING_MANAGER"));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void exportsAllPurchasingDatasetsInOneWorkbook() {
        when(repository.findPurchaseOrders(42L, null, null, null)).thenReturn(List.of());
        when(repository.findGoodsReceipts(42L, null, null, null)).thenReturn(List.of());
        when(repository.findPurchaseInvoices(42L, null, null, null)).thenReturn(List.of());
        when(repository.findPurchaseReturns(42L, null, null, null)).thenReturn(List.of());

        byte[] workbook = service.exportAll(null, null, null);

        assertThat(workbook).isNotEmpty();
        verify(repository).findPurchaseOrders(eq(42L), eq(null), eq(null), eq(null));
        verify(repository).findGoodsReceipts(eq(42L), eq(null), eq(null), eq(null));
        verify(repository).findPurchaseInvoices(eq(42L), eq(null), eq(null), eq(null));
        verify(repository).findPurchaseReturns(eq(42L), eq(null), eq(null), eq(null));
    }

    @Test
    void exportsTenantScopedPurchaseOrders() {
        when(repository.findPurchaseOrders(42L, 5L, 8L, "APPROVED")).thenReturn(List.of(
                new PurchasingExportRepository.PurchaseOrderExportRow(
                        1L, 5L, 8L, 9L, "PO-2026-000001", LocalDate.of(2026, 8, 25),
                        null, "APPROVED", 1L, 2L, 10L, 11L,
                        new BigDecimal("2.000000"), new BigDecimal("1.000000"), new BigDecimal("10.50"))));

        byte[] workbook = service.export(5L, 8L, "APPROVED");

        assertThat(workbook).isNotEmpty();
        verify(repository).findPurchaseOrders(eq(42L), eq(5L), eq(8L), eq("APPROVED"));
    }
}
