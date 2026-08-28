package com.none.erp.reporting.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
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
}
