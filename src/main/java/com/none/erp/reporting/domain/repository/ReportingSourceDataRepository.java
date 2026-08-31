package com.none.erp.reporting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Read-only source-data port for the operational dashboard. The reporting module is allowlisted
 * to read the operational tables it aggregates (sales, payments, payment_methods,
 * inventory_balances, warehouses, product_batches, products, tax_documents); this port keeps the
 * aggregation queries out of the application service.
 */
public interface ReportingSourceDataRepository {

    Optional<SalesTotals> sumSales(Long organizationId, LocalDate from, LocalDate to);

    List<PaymentMixRow> sumPaymentsByMethod(Long organizationId, LocalDate from, LocalDate to);

    Optional<InventoryTotals> sumInventoryBalances(Long organizationId);

    long countLowStockBalances(Long organizationId);

    long countBatchesExpiringBetween(Long organizationId, LocalDate from, LocalDate to);

    Optional<TaxDocumentTotals> sumTaxDocuments(Long organizationId, LocalDate from, LocalDate to);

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
