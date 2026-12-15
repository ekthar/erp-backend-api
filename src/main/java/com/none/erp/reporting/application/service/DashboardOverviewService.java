package com.none.erp.reporting.application.service;

import com.none.erp.accounting.contract.AccountingReportsContract;
import com.none.erp.accounting.contract.AccountingReportsContract.AccountingSnapshot;
import com.none.erp.accounting.contract.AccountingReportsContract.AgingSnapshot;
import com.none.erp.reporting.application.dto.ReportingDto;
import com.none.erp.reporting.application.dto.ReportingDto.AgingOverview;
import com.none.erp.reporting.application.dto.ReportingDto.RecentTransaction;
import com.none.erp.reporting.application.dto.ReportingDto.TrendPoint;
import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Composes the backoffice dashboard overview: KPI figures, the sales-vs-purchase trend,
 * receivable aging, top products, recent transactions, and low-stock items. Operational
 * data comes from {@link ReportingSourceDataRepository}; the accounting-owned AR/AP aging
 * and cash &amp; bank balances come through the {@link AccountingReportsContract} port.
 */
@Service
public class DashboardOverviewService {

    private static final int TOP_PRODUCT_LIMIT = 6;
    private static final int RECENT_TRANSACTION_LIMIT = 8;
    private static final int LOW_STOCK_LIMIT = 6;
    /** Trend spans longer than this many months are grouped by month, shorter ones by day. */
    private static final long MONTHLY_TREND_THRESHOLD = 2;

    private final ReportingSourceDataRepository sourceDataRepository;
    private final AccountingReportsContract accountingReportsContract;

    public DashboardOverviewService(ReportingSourceDataRepository sourceDataRepository,
                                    AccountingReportsContract accountingReportsContract) {
        this.sourceDataRepository = sourceDataRepository;
        this.accountingReportsContract = accountingReportsContract;
    }

    @Transactional(readOnly = true)
    public ReportingDto.DashboardOverviewResponse overview(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Report dates must be present and ordered");
        }
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        if (organizationId == null) {
            throw new MissingOrganizationContextException();
        }

        // Delta baselines: the immediately preceding window of the same length.
        long windowDays = ChronoUnit.DAYS.between(from, to) + 1;
        LocalDate previousFrom = from.minusDays(windowDays);
        LocalDate previousTo = from.minusDays(1);

        BigDecimal sales = money(sumSalesTotal(organizationId, from, to));
        BigDecimal previousSales = money(sumSalesTotal(organizationId, previousFrom, previousTo));
        BigDecimal collections = money(sumCollectionsTotal(organizationId, from, to));
        BigDecimal previousCollections = money(sumCollectionsTotal(organizationId, previousFrom, previousTo));

        AccountingSnapshot accounting = accountingReportsContract.accountingSnapshot(organizationId, LocalDate.now());
        AgingSnapshot receivables = accounting.receivables();
        AgingSnapshot payables = accounting.payables();

        return new ReportingDto.DashboardOverviewResponse(
                from, to,
                new ReportingDto.Kpis(
                        sales, deltaPct(sales, previousSales),
                        collections, deltaPct(collections, previousCollections),
                        money(receivables.total()), money(overdue(receivables)),
                        money(payables.total()), money(overdue(payables)),
                        money(accounting.cashAndBank()),
                        money(sourceDataRepository.totalStockValue(organizationId).orElse(BigDecimal.ZERO)),
                        sourceDataRepository.countLowStockBalances(organizationId)),
                trend(organizationId, from, to),
                agingOverview(receivables),
                sourceDataRepository.topProductsBySalesValue(organizationId, from, to, TOP_PRODUCT_LIMIT)
                        .stream()
                        .map(row -> new ReportingDto.TopProduct(row.productName(), money(row.salesValue())))
                        .toList(),
                recentTransactions(organizationId),
                sourceDataRepository.lowStockItems(organizationId, LOW_STOCK_LIMIT)
                        .stream()
                        .map(row -> new ReportingDto.LowStockItem(row.sku(), row.productName(),
                                money(row.quantity())))
                        .toList());
    }

    private BigDecimal sumSalesTotal(Long organizationId, LocalDate from, LocalDate to) {
        return sourceDataRepository.sumSales(organizationId, from, to)
                .map(ReportingSourceDataRepository.SalesTotals::grandTotal)
                .orElse(BigDecimal.ZERO);
    }

    private BigDecimal sumCollectionsTotal(Long organizationId, LocalDate from, LocalDate to) {
        return sourceDataRepository.sumPaymentsByMethod(organizationId, from, to).stream()
                .map(ReportingSourceDataRepository.PaymentMixRow::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal overdue(AgingSnapshot snapshot) {
        return snapshot.days1To30().add(snapshot.days31To60())
                .add(snapshot.days61To90()).add(snapshot.days90Plus());
    }

    private AgingOverview agingOverview(AgingSnapshot snapshot) {
        return new AgingOverview(money(snapshot.total()), money(snapshot.current()),
                money(snapshot.days1To30()), money(snapshot.days31To60()),
                money(snapshot.days61To90()), money(snapshot.days90Plus()));
    }

    /**
     * Merges the sales and purchase trends on a shared period axis, zero-filling gaps so the
     * chart always receives dense, aligned series.
     */
    private List<TrendPoint> trend(Long organizationId, LocalDate from, LocalDate to) {
        String pattern = ChronoUnit.MONTHS.between(from.withDayOfMonth(1), to) >= MONTHLY_TREND_THRESHOLD
                ? "YYYY-MM"
                : "YYYY-MM-DD";
        Map<String, TrendPoint> byPeriod = new LinkedHashMap<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            String period = periodOf(date, pattern);
            byPeriod.put(period, new TrendPoint(period, BigDecimal.ZERO, BigDecimal.ZERO));
        }
        for (ReportingSourceDataRepository.TrendPoint point
                : sourceDataRepository.salesTrend(organizationId, from, to, pattern)) {
            merge(byPeriod, point.period(), point.total(), true);
        }
        for (ReportingSourceDataRepository.TrendPoint point
                : sourceDataRepository.purchasesTrend(organizationId, from, to, pattern)) {
            merge(byPeriod, point.period(), point.total(), false);
        }
        return new ArrayList<>(byPeriod.values());
    }

    private void merge(Map<String, TrendPoint> byPeriod, String period, BigDecimal total, boolean sales) {
        TrendPoint existing = byPeriod.computeIfAbsent(period,
                key -> new TrendPoint(key, BigDecimal.ZERO, BigDecimal.ZERO));
        byPeriod.put(period, sales
                ? new TrendPoint(period, money(total), existing.purchases())
                : new TrendPoint(period, existing.sales(), money(total)));
    }

    private String periodOf(LocalDate date, String pattern) {
        return "YYYY-MM".equals(pattern)
                ? date.toString().substring(0, 7)
                : date.toString();
    }

    private List<RecentTransaction> recentTransactions(Long organizationId) {
        List<RecentTransaction> merged = new ArrayList<>();
        for (ReportingSourceDataRepository.RecentSaleRow row
                : sourceDataRepository.recentSales(organizationId, RECENT_TRANSACTION_LIMIT)) {
            merged.add(new RecentTransaction("Sale", row.saleNo(),
                    partyOrDefault(row.partyName()), money(row.grandTotal()),
                    statusOf(row.status()), row.createdAt()));
        }
        for (ReportingSourceDataRepository.RecentPurchaseRow row
                : sourceDataRepository.recentPurchases(organizationId, RECENT_TRANSACTION_LIMIT)) {
            merged.add(new RecentTransaction("Purchase", row.invoiceNo(),
                    partyOrDefault(row.partyName()), money(row.grandTotal()).negate(),
                    statusOf(row.status()), row.createdAt()));
        }
        return merged.stream()
                .sorted(Comparator.comparing(RecentTransaction::occurredAt).reversed())
                .limit(RECENT_TRANSACTION_LIMIT)
                .toList();
    }

    private String partyOrDefault(String partyName) {
        return Optional.ofNullable(partyName).filter(name -> !name.isBlank())
                .orElse("Walk-in customer");
    }

    private String statusOf(String status) {
        return status == null ? "unknown" : status.toLowerCase();
    }

    /** Percentage change against the previous window; null when there is no baseline to compare. */
    private BigDecimal deltaPct(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() <= 0) {
            return null;
        }
        return current.subtract(previous)
                .divide(previous, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(1, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
