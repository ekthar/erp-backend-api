package com.none.erp.reporting.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class ReportingDto {
    private ReportingDto() { }

    public record SalesSummary(LocalDate from, LocalDate to, long saleCount,
                               BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal total) { }

    public record PaymentMix(String paymentMethod, long transactionCount, BigDecimal amount) { }

    public record InventoryStatus(long productCount, BigDecimal quantity, BigDecimal reservedQuantity,
                                  long lowStockCount, long expiringBatchCount) { }

    public record TaxSummary(LocalDate from, LocalDate to, BigDecimal taxableAmount,
                             BigDecimal taxAmount, long documentCount) { }

    public record DashboardResponse(SalesSummary sales, List<PaymentMix> payments,
                                    InventoryStatus inventory, TaxSummary tax) { }

    /** Full business-overview payload behind the backoffice dashboard page. */
    public record DashboardOverviewResponse(LocalDate from, LocalDate to, Kpis kpis,
                                            List<TrendPoint> trend, AgingOverview receivables,
                                            List<TopProduct> topProducts,
                                            List<RecentTransaction> recentTransactions,
                                            List<LowStockItem> lowStockItems) { }

    /** Headline figures for the KPI tiles; delta percentages are null when there is no baseline. */
    public record Kpis(BigDecimal sales, BigDecimal salesDeltaPct, BigDecimal collections,
                       BigDecimal collectionsDeltaPct, BigDecimal receivables,
                       BigDecimal receivablesOverdue, BigDecimal payables, BigDecimal payablesOverdue,
                       BigDecimal cashAndBank, BigDecimal stockValue, long lowStockCount) { }

    /** One chart bucket: {@code period} is a YYYY-MM (or YYYY-MM-DD) key, zero-filled by the service. */
    public record TrendPoint(String period, BigDecimal sales, BigDecimal purchases) { }

    /** Receivable outstanding split by the standard days-past-due buckets. */
    public record AgingOverview(BigDecimal total, BigDecimal current, BigDecimal days1To30,
                                BigDecimal days31To60, BigDecimal days61To90, BigDecimal days90Plus) { }

    /** One top-products slice by sales value. */
    public record TopProduct(String name, BigDecimal value) { }

    /** One activity-feed row; {@code amount} is signed (purchases negative). */
    public record RecentTransaction(String type, String documentNo, String party, BigDecimal amount,
                                    String status, OffsetDateTime occurredAt) { }

    /** One product at or below zero on-hand quantity. */
    public record LowStockItem(String sku, String name, BigDecimal quantity) { }
}
