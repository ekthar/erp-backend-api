package com.none.erp.reporting.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable response records for the event-fed reporting read models. These are the
 * shapes returned by the {@code /api/v1/reports/read/*} endpoints, each sourced ONLY from
 * a {@code reporting_*} table.
 */
public final class ReportingReadModelDto {

    private ReportingReadModelDto() {
    }

    public record DailySalesRow(Long organizationId, Long storeId, LocalDate businessDate, String currency,
                                long saleCount, BigDecimal grossAmount, BigDecimal discountAmount,
                                BigDecimal taxAmount, BigDecimal netAmount) {
    }

    public record SalesByProductRow(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                    Long productUnitId, BigDecimal quantity, BigDecimal netAmount,
                                    BigDecimal taxAmount, BigDecimal costAmount, BigDecimal marginAmount) {
    }

    public record TaxSummaryRow(Long organizationId, Long storeId, LocalDate businessDate,
                                BigDecimal taxableAmount, BigDecimal taxAmount, long documentCount) {
    }

    public record PaymentMethodRow(Long organizationId, Long storeId, LocalDate businessDate, String paymentMethod,
                                   long transactionCount, BigDecimal amount) {
    }

    public record InventoryValuationRow(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                        BigDecimal quantityDelta, BigDecimal valuationDelta) {
    }
}
