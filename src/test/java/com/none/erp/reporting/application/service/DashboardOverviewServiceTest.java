package com.none.erp.reporting.application.service;

import com.none.erp.accounting.contract.AccountingReportsContract;
import com.none.erp.accounting.contract.AccountingReportsContract.AccountingSnapshot;
import com.none.erp.accounting.contract.AccountingReportsContract.AgingSnapshot;
import com.none.erp.reporting.application.dto.ReportingDto;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Unit tests for the dashboard-overview composition (no Spring context). */
class DashboardOverviewServiceTest {

    private static final Long ORG = 42L;
    private static final LocalDate FROM = LocalDate.of(2026, 9, 1);
    private static final LocalDate TO = LocalDate.of(2026, 9, 30);
    private static final OffsetDateTime AT = OffsetDateTime.of(LocalDateTime.of(2026, 9, 29, 10, 42), ZoneOffset.UTC);

    private ReportingSourceDataRepository sourceData;
    private AccountingReportsContract accounting;
    private DashboardOverviewService service;

    @BeforeEach
    void setUp() {
        sourceData = mock(ReportingSourceDataRepository.class);
        accounting = mock(AccountingReportsContract.class);
        service = new DashboardOverviewService(sourceData, accounting);
        CurrentUserContext.set(7L, ORG);
        stubDefaults();
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private void stubDefaults() {
        when(sourceData.sumSales(eq(ORG), any(), any())).thenReturn(Optional.empty());
        when(sourceData.sumPaymentsByMethod(eq(ORG), any(), any())).thenReturn(List.of());
        when(sourceData.totalStockValue(ORG)).thenReturn(Optional.of(new BigDecimal("709246.555")));
        when(sourceData.countLowStockBalances(ORG)).thenReturn(3L);
        when(sourceData.salesTrend(eq(ORG), any(), any(), anyString())).thenReturn(List.of());
        when(sourceData.purchasesTrend(eq(ORG), any(), any(), anyString())).thenReturn(List.of());
        when(sourceData.topProductsBySalesValue(eq(ORG), any(), any(), anyInt())).thenReturn(List.of());
        when(sourceData.recentSales(eq(ORG), anyInt())).thenReturn(List.of());
        when(sourceData.recentPurchases(eq(ORG), anyInt())).thenReturn(List.of());
        when(sourceData.lowStockItems(eq(ORG), anyInt())).thenReturn(List.of());
        when(accounting.accountingSnapshot(eq(ORG), any())).thenReturn(new AccountingSnapshot(
                new BigDecimal("2659690.00"),
                aging(1472750, 393246, 301740, 204264, 303180, 270320),
                aging(3648280, 3648280, 0, 0, 0, 0)));
    }

    private static AgingSnapshot aging(long total, long current, long d1, long d2, long d3, long d4) {
        return new AgingSnapshot(new BigDecimal(total), new BigDecimal(current), new BigDecimal(d1),
                new BigDecimal(d2), new BigDecimal(d3), new BigDecimal(d4));
    }

    @Test
    void composesKpisFromSources() {
        when(sourceData.sumSales(ORG, FROM, TO)).thenReturn(Optional.of(
                new ReportingSourceDataRepository.SalesTotals(120L, BigDecimal.TEN, BigDecimal.ONE,
                        BigDecimal.TEN, new BigDecimal("384620.50"))));
        when(sourceData.sumSales(ORG, FROM.minusDays(30), FROM.minusDays(1))).thenReturn(Optional.of(
                new ReportingSourceDataRepository.SalesTotals(110L, BigDecimal.TEN, BigDecimal.ONE,
                        BigDecimal.TEN, new BigDecimal("342000.00"))));
        when(sourceData.sumPaymentsByMethod(ORG, FROM, TO)).thenReturn(List.of(
                new ReportingSourceDataRepository.PaymentMixRow("CASH", 40L, new BigDecimal("112400.00")),
                new ReportingSourceDataRepository.PaymentMixRow("UPI", 60L, new BigDecimal("100000.00"))));

        ReportingDto.DashboardOverviewResponse response = service.overview(FROM, TO);

        assertEquals(new BigDecimal("384620.50"), response.kpis().sales());
        assertEquals(new BigDecimal("212400.00"), response.kpis().collections());
        // (384620.50 - 342000.00) / 342000.00 = 12.46% up
        assertEquals(new BigDecimal("12.5"), response.kpis().salesDeltaPct());
        assertEquals(new BigDecimal("1472750.00"), response.kpis().receivables());
        assertEquals(new BigDecimal("1079504.00"), response.kpis().receivablesOverdue());
        assertEquals(new BigDecimal("2659690.00"), response.kpis().cashAndBank());
        assertEquals(new BigDecimal("709246.56"), response.kpis().stockValue());
        assertEquals(3L, response.kpis().lowStockCount());
    }

    @Test
    void deltaPctIsNullWithoutBaseline() {
        ReportingDto.DashboardOverviewResponse response = service.overview(FROM, TO);
        assertNull(response.kpis().salesDeltaPct());
        assertNull(response.kpis().collectionsDeltaPct());
    }

    @Test
    void dailyRangeProducesZeroFilledDailyTrend() {
        when(sourceData.salesTrend(eq(ORG), eq(FROM), eq(TO), eq("YYYY-MM-DD"))).thenReturn(List.of(
                new ReportingSourceDataRepository.TrendPoint("2026-09-15", new BigDecimal("100.00"))));
        when(sourceData.purchasesTrend(eq(ORG), eq(FROM), eq(TO), eq("YYYY-MM-DD"))).thenReturn(List.of(
                new ReportingSourceDataRepository.TrendPoint("2026-09-16", new BigDecimal("80.00"))));

        ReportingDto.DashboardOverviewResponse response = service.overview(FROM, TO);

        assertEquals(30, response.trend().size());
        assertEquals(LocalDate.of(2026, 9, 1).toString(), response.trend().get(0).period());
        assertEquals("2026-09-15", response.trend().get(14).period());
        assertEquals(new BigDecimal("100.00"), response.trend().get(14).sales());
        assertEquals(new BigDecimal("80.00"), response.trend().get(15).purchases());
        assertEquals(BigDecimal.ZERO, response.trend().get(0).sales());
    }

    @Test
    void annualRangeUsesMonthlyPeriods() {
        LocalDate from = LocalDate.of(2025, 10, 1);
        when(sourceData.salesTrend(eq(ORG), eq(from), eq(TO), eq("YYYY-MM"))).thenReturn(List.of(
                new ReportingSourceDataRepository.TrendPoint("2025-10", new BigDecimal("6820400.00"))));
        when(sourceData.purchasesTrend(eq(ORG), eq(from), eq(TO), eq("YYYY-MM"))).thenReturn(List.of(
                new ReportingSourceDataRepository.TrendPoint("2025-10", new BigDecimal("5210300.00"))));

        ReportingDto.DashboardOverviewResponse response = service.overview(from, TO);

        assertEquals(12, response.trend().size());
        assertEquals("2025-10", response.trend().get(0).period());
        assertEquals(new BigDecimal("6820400.00"), response.trend().get(0).sales());
        assertEquals(new BigDecimal("5210300.00"), response.trend().get(0).purchases());
        assertEquals("2026-09", response.trend().get(11).period());
    }

    @Test
    void mergesRecentTransactionsNewestFirstWithSignedPurchases() {
        when(sourceData.recentSales(ORG, 8)).thenReturn(List.of(
                new ReportingSourceDataRepository.RecentSaleRow("S-2", "Lulu Hypermarket",
                        new BigDecimal("184250.00"), "COMPLETED", AT),
                new ReportingSourceDataRepository.RecentSaleRow("S-1", null,
                        new BigDecimal("2486.50"), "COMPLETED", AT.minusSeconds(600))));
        when(sourceData.recentPurchases(ORG, 8)).thenReturn(List.of(
                new ReportingSourceDataRepository.RecentPurchaseRow("P-1", "Hindustan Unilever Ltd",
                        new BigDecimal("312840.00"), "UNPAID", AT.minusSeconds(300))));

        List<ReportingDto.RecentTransaction> transactions = service.overview(FROM, TO).recentTransactions();

        assertEquals(3, transactions.size());
        assertEquals("S-2", transactions.get(0).documentNo());
        assertEquals("Purchase", transactions.get(1).type());
        assertEquals(new BigDecimal("-312840.00"), transactions.get(1).amount());
        assertEquals("completed", transactions.get(0).status());
        assertEquals("unpaid", transactions.get(1).status());
        // Missing party name falls back to walk-in
        assertEquals("Walk-in customer", transactions.get(2).party());
    }

    @Test
    void mapsTopProductsAndLowStock() {
        when(sourceData.topProductsBySalesValue(ORG, FROM, TO, 6)).thenReturn(List.of(
                new ReportingSourceDataRepository.TopProductRow("Fortune Sunflower Oil",
                        new BigDecimal("191912.00"))));
        when(sourceData.lowStockItems(ORG, 6)).thenReturn(List.of(
                new ReportingSourceDataRepository.LowStockRow("ITM-1012", "Parle-G Gold Biscuits 1kg",
                        new BigDecimal("-2.000000"))));

        ReportingDto.DashboardOverviewResponse response = service.overview(FROM, TO);

        assertEquals("Fortune Sunflower Oil", response.topProducts().get(0).name());
        assertEquals(new BigDecimal("191912.00"), response.topProducts().get(0).value());
        assertEquals("ITM-1012", response.lowStockItems().get(0).sku());
        assertEquals(new BigDecimal("-2.00"), response.lowStockItems().get(0).quantity());
    }

    @Test
    void validatesDates() {
        assertThrows(IllegalArgumentException.class, () -> service.overview(null, TO));
        assertThrows(IllegalArgumentException.class, () -> service.overview(TO, FROM));
    }

    @Test
    void requiresOrganizationContext() {
        CurrentUserContext.clear();
        assertThrows(MissingOrganizationContextException.class, () -> service.overview(FROM, TO));
    }
}
