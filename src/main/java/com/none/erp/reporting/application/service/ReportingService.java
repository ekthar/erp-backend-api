package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.dto.ReportingDto;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository.InventoryTotals;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository.SalesTotals;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository.TaxDocumentTotals;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class ReportingService {
    private final ReportingSourceDataRepository sourceDataRepository;

    public ReportingService(ReportingSourceDataRepository sourceDataRepository) {
        this.sourceDataRepository = sourceDataRepository;
    }

    @Transactional(readOnly = true)
    public ReportingDto.DashboardResponse dashboard(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Report dates must be present and ordered");
        }
        Long organizationId = effectiveOrganizationId();
        ReportingDto.SalesSummary sales = sales(organizationId, from, to);
        return new ReportingDto.DashboardResponse(sales, payments(organizationId, from, to),
                inventory(organizationId), tax(organizationId, from, to));
    }

    private ReportingDto.SalesSummary sales(Long organizationId, LocalDate from, LocalDate to) {
        SalesTotals totals = sourceDataRepository.sumSales(organizationId, from, to).orElse(null);
        return new ReportingDto.SalesSummary(from, to, totals == null ? 0 : totals.saleCount(),
                money(totals == null ? null : totals.subtotal()), money(totals == null ? null : totals.discountAmount()),
                money(totals == null ? null : totals.taxAmount()), money(totals == null ? null : totals.grandTotal()));
    }

    private List<ReportingDto.PaymentMix> payments(Long organizationId, LocalDate from, LocalDate to) {
        return sourceDataRepository.sumPaymentsByMethod(organizationId, from, to).stream()
                .map(row -> new ReportingDto.PaymentMix(row.paymentMethodName(), row.transactionCount(),
                        money(row.amount())))
                .toList();
    }

    private ReportingDto.InventoryStatus inventory(Long organizationId) {
        InventoryTotals totals = sourceDataRepository.sumInventoryBalances(organizationId).orElse(null);
        long lowStock = sourceDataRepository.countLowStockBalances(organizationId);
        long expiring = sourceDataRepository.countBatchesExpiringBetween(organizationId,
                LocalDate.now(), LocalDate.now().plusDays(30));
        return new ReportingDto.InventoryStatus(totals == null ? 0 : value(totals.productCount()),
                money(totals == null ? null : totals.quantity()),
                money(totals == null ? null : totals.reservedQuantity()), lowStock, expiring);
    }

    private ReportingDto.TaxSummary tax(Long organizationId, LocalDate from, LocalDate to) {
        TaxDocumentTotals totals = sourceDataRepository.sumTaxDocuments(organizationId, from, to).orElse(null);
        return new ReportingDto.TaxSummary(from, to, money(totals == null ? null : totals.taxableAmount()),
                money(totals == null ? null : totals.taxAmount()), totals == null ? 0 : value(totals.documentCount()));
    }

    private Long effectiveOrganizationId() {
        Long id = CurrentUserContext.getEffectiveOrganizationId();
        if (id == null) throw new MissingOrganizationContextException();
        return id;
    }

    private long value(Long value) { return value == null ? 0 : value; }

    private BigDecimal money(BigDecimal value) { return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value.setScale(2, RoundingMode.HALF_UP); }
}
