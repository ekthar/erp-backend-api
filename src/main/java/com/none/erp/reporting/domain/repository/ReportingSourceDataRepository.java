package com.none.erp.reporting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Read-only source-data port for the operational dashboard. The reporting module is allowlisted
 * to read the operational tables it aggregates (sales, payments, payment_methods, sale_lines,
 * purchase_invoices, parties, inventory_balances, warehouses, product_batches, products,
 * tax_documents); this port keeps the aggregation queries out of the application service.
 */
public interface ReportingSourceDataRepository {

    Optional<SalesTotals> sumSales(Long organizationId, LocalDate from, LocalDate to);

    List<PaymentMixRow> sumPaymentsByMethod(Long organizationId, LocalDate from, LocalDate to);

    Optional<InventoryTotals> sumInventoryBalances(Long organizationId);

    long countLowStockBalances(Long organizationId);

    long countBatchesExpiringBetween(Long organizationId, LocalDate from, LocalDate to);

    Optional<TaxDocumentTotals> sumTaxDocuments(Long organizationId, LocalDate from, LocalDate to);

    /** Aggregated posted/returned sales grouped by {@code to_char(business_date, pattern)}. */
    List<TrendPoint> salesTrend(Long organizationId, LocalDate from, LocalDate to, String periodPattern);

    /** Aggregated purchase-invoice grand totals grouped by {@code to_char(invoice_date, pattern)}. */
    List<TrendPoint> purchasesTrend(Long organizationId, LocalDate from, LocalDate to, String periodPattern);

    /** Top products by completed/returned sales line value in the window. */
    List<TopProductRow> topProductsBySalesValue(Long organizationId, LocalDate from, LocalDate to, int limit);

    /** Most recent sales headers (newest first) with party display names. */
    List<RecentSaleRow> recentSales(Long organizationId, int limit);

    /** Most recent purchase-invoice headers (newest first) with supplier display names. */
    List<RecentPurchaseRow> recentPurchases(Long organizationId, int limit);

    /** Cost value of on-hand inventory: sum(quantity × product_batches.cost_price). */
    Optional<BigDecimal> totalStockValue(Long organizationId);

    /** Products whose total on-hand quantity is at or below zero (no reorder level exists). */
    List<LowStockRow> lowStockItems(Long organizationId, int limit);

    /** One trend bucket: {@code period} is the to_char formatted business/invoice date. */
    record TrendPoint(String period, BigDecimal total) { }

    /** One top-products slice: sales value per product name. */
    record TopProductRow(String productName, BigDecimal salesValue) { }

    /** One recent-sales row for the dashboard activity feed. */
    record RecentSaleRow(String saleNo, String partyName, BigDecimal grandTotal,
                         String status, OffsetDateTime createdAt) { }

    /** One recent-purchase row for the dashboard activity feed. */
    record RecentPurchaseRow(String invoiceNo, String partyName, BigDecimal grandTotal,
                             String status, OffsetDateTime createdAt) { }

    /** One low-stock row: product SKU/name with its total on-hand quantity. */
    record LowStockRow(String sku, String productName, BigDecimal quantity) { }

    /** Aggregated completed/returned sales for the dashboard window. */
    record SalesTotals(Long saleCount, BigDecimal subtotal, BigDecimal discountAmount,
                       BigDecimal taxAmount, BigDecimal grandTotal) { }

    /** One payment-method slice of the payment mix. */
    record PaymentMixRow(String paymentMethodName, Long transactionCount, BigDecimal amount) { }

    /** Aggregated inventory balances across the organization's warehouses. */
    record InventoryTotals(Long productCount, BigDecimal quantity, BigDecimal reservedQuantity) { }

    /** Aggregated tax document totals for the dashboard window. */
    record TaxDocumentTotals(Long documentCount, BigDecimal taxableAmount, BigDecimal taxAmount) { }
}
