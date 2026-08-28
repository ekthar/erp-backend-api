package com.none.erp.reporting.application.projection;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Test double that emulates the natural-key accumulating upsert semantics of the real jOOQ
 * repository entirely in memory, so projector aggregation/idempotency logic can be asserted at
 * the unit level (the DB "ON CONFLICT ... ADD" behavior is reproduced here). Not a Mockito mock
 * because we need real accumulation math; where the guide calls for mocking the repo, the
 * query-service test uses Mockito directly.
 */
public class InMemoryReportingReadModelRepository implements ReportingReadModelRepository {

    public final Map<String, long[]> cursors = new HashMap<>();
    public final Map<String, ReportingReadModelDto.DailySalesRow> daily = new HashMap<>();
    public final Map<String, ReportingReadModelDto.SalesByProductRow> byProduct = new HashMap<>();
    public final Map<String, ReportingReadModelDto.TaxSummaryRow> tax = new HashMap<>();
    public final Map<String, ReportingReadModelDto.PaymentMethodRow> payment = new HashMap<>();
    public final Map<String, ReportingReadModelDto.InventoryValuationRow> inventory = new HashMap<>();

    private static String key(Object... parts) {
        StringBuilder sb = new StringBuilder();
        for (Object p : parts) {
            sb.append(p).append('|');
        }
        return sb.toString();
    }

    @Override
    public void lockProjectionCursor(Long organizationId, String projectionName) {
        // No distributed lock in the in-memory double; ingestion is single-threaded in tests.
    }

    @Override
    public long currentCursor(Long organizationId, String projectionName) {
        long[] v = cursors.get(key(organizationId, projectionName));
        return v == null ? 0L : v[0];
    }

    @Override
    public void advanceCursor(Long organizationId, String projectionName, long lastOutboxEventId) {
        cursors.put(key(organizationId, projectionName), new long[]{lastOutboxEventId});
    }

    @Override
    public void resetCursor(Long organizationId, String projectionName) {
        cursors.put(key(organizationId, projectionName), new long[]{0L});
    }

    @Override
    public void accumulateDailySales(Long organizationId, Long storeId, LocalDate businessDate, String currency,
                                     long saleCountDelta, BigDecimal grossDelta, BigDecimal discountDelta,
                                     BigDecimal taxDelta, BigDecimal netDelta) {
        String k = key(organizationId, storeId, businessDate, currency);
        ReportingReadModelDto.DailySalesRow r = daily.get(k);
        long count = saleCountDelta;
        BigDecimal gross = grossDelta, disc = discountDelta, taxA = taxDelta, net = netDelta;
        if (r != null) {
            count += r.saleCount();
            gross = gross.add(r.grossAmount());
            disc = disc.add(r.discountAmount());
            taxA = taxA.add(r.taxAmount());
            net = net.add(r.netAmount());
        }
        daily.put(k, new ReportingReadModelDto.DailySalesRow(
                organizationId, storeId, businessDate, currency, count, gross, disc, taxA, net));
    }

    @Override
    public void clearDailySales(Long organizationId) {
        daily.entrySet().removeIf(e -> e.getValue().organizationId().equals(organizationId));
    }

    @Override
    public List<ReportingReadModelDto.DailySalesRow> findDailySales(Long organizationId, LocalDate from,
                                                                    LocalDate to, int offset, int limit) {
        return new ArrayList<>(daily.values());
    }

    @Override
    public void accumulateSalesByProduct(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                         Long productUnitId, BigDecimal quantityDelta, BigDecimal netDelta,
                                         BigDecimal taxDelta, BigDecimal costDelta, BigDecimal marginDelta) {
        String k = key(organizationId, storeId, businessDate, productId, productUnitId);
        ReportingReadModelDto.SalesByProductRow r = byProduct.get(k);
        BigDecimal qty = quantityDelta, net = netDelta, taxA = taxDelta, cost = costDelta, margin = marginDelta;
        if (r != null) {
            qty = qty.add(r.quantity());
            net = net.add(r.netAmount());
            taxA = taxA.add(r.taxAmount());
            cost = cost.add(r.costAmount());
            margin = margin.add(r.marginAmount());
        }
        byProduct.put(k, new ReportingReadModelDto.SalesByProductRow(
                organizationId, storeId, businessDate, productId, productUnitId, qty, net, taxA, cost, margin));
    }

    @Override
    public void clearSalesByProduct(Long organizationId) {
        byProduct.entrySet().removeIf(e -> e.getValue().organizationId().equals(organizationId));
    }

    @Override
    public List<ReportingReadModelDto.SalesByProductRow> findSalesByProduct(Long organizationId, LocalDate from,
                                                                            LocalDate to, int offset, int limit) {
        return new ArrayList<>(byProduct.values());
    }

    @Override
    public void accumulateTaxSummary(Long organizationId, Long storeId, LocalDate businessDate,
                                     BigDecimal taxableDelta, BigDecimal taxDelta, long documentCountDelta) {
        String k = key(organizationId, storeId, businessDate);
        ReportingReadModelDto.TaxSummaryRow r = tax.get(k);
        BigDecimal taxable = taxableDelta, taxA = taxDelta;
        long docs = documentCountDelta;
        if (r != null) {
            taxable = taxable.add(r.taxableAmount());
            taxA = taxA.add(r.taxAmount());
            docs += r.documentCount();
        }
        tax.put(k, new ReportingReadModelDto.TaxSummaryRow(organizationId, storeId, businessDate, taxable, taxA, docs));
    }

    @Override
    public void clearTaxSummary(Long organizationId) {
        tax.entrySet().removeIf(e -> e.getValue().organizationId().equals(organizationId));
    }

    @Override
    public List<ReportingReadModelDto.TaxSummaryRow> findTaxSummary(Long organizationId, LocalDate from,
                                                                    LocalDate to, int offset, int limit) {
        return new ArrayList<>(tax.values());
    }

    @Override
    public void accumulatePaymentMethod(Long organizationId, Long storeId, LocalDate businessDate, String paymentMethod,
                                        long transactionCountDelta, BigDecimal amountDelta) {
        String k = key(organizationId, storeId, businessDate, paymentMethod);
        ReportingReadModelDto.PaymentMethodRow r = payment.get(k);
        long count = transactionCountDelta;
        BigDecimal amount = amountDelta;
        if (r != null) {
            count += r.transactionCount();
            amount = amount.add(r.amount());
        }
        payment.put(k, new ReportingReadModelDto.PaymentMethodRow(
                organizationId, storeId, businessDate, paymentMethod, count, amount));
    }

    @Override
    public void clearPaymentMethods(Long organizationId) {
        payment.entrySet().removeIf(e -> e.getValue().organizationId().equals(organizationId));
    }

    @Override
    public List<ReportingReadModelDto.PaymentMethodRow> findPaymentMethods(Long organizationId, LocalDate from,
                                                                           LocalDate to, int offset, int limit) {
        return new ArrayList<>(payment.values());
    }

    @Override
    public void accumulateInventoryValuation(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                             BigDecimal quantityDelta, BigDecimal valuationDelta) {
        String k = key(organizationId, storeId, businessDate, productId);
        ReportingReadModelDto.InventoryValuationRow r = inventory.get(k);
        BigDecimal qty = quantityDelta, val = valuationDelta;
        if (r != null) {
            qty = qty.add(r.quantityDelta());
            val = val.add(r.valuationDelta());
        }
        inventory.put(k, new ReportingReadModelDto.InventoryValuationRow(
                organizationId, storeId, businessDate, productId, qty, val));
    }

    @Override
    public void clearInventoryValuation(Long organizationId) {
        inventory.entrySet().removeIf(e -> e.getValue().organizationId().equals(organizationId));
    }

    @Override
    public List<ReportingReadModelDto.InventoryValuationRow> findInventoryValuation(Long organizationId, LocalDate from,
                                                                                    LocalDate to, int offset, int limit) {
        return new ArrayList<>(inventory.values());
    }
}
