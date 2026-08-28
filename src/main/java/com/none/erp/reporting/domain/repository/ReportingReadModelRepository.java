package com.none.erp.reporting.domain.repository;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Reporting-OWNED persistence port for the event-fed read models. Every method touches
 * ONLY {@code reporting_*} tables (plus organizations/stores FKs), so the reporting read
 * and projection paths never cross a module boundary into operational tables.
 *
 * <p>The {@code accumulate*} methods are natural-key upserts: on conflict they ADD the
 * incremental measures, which keeps aggregation correct and makes projectors idempotent
 * when combined with the projection cursor.</p>
 */
public interface ReportingReadModelRepository {

    // --- projection cursor (idempotent replay) ---

    /**
     * Acquires a transaction-scoped exclusive lock for the given org + projection so that
     * concurrent ingestion cycles (e.g. a horizontally scaled poller with more than one instance)
     * cannot read the same cursor value, dispatch the same outbox rows, and double-count the
     * accumulating upserts. The lock MUST be taken at the start of the projection transaction,
     * before {@link #currentCursor}, and is released automatically when that transaction
     * commits or rolls back. Implementations that cannot hold a distributed lock (e.g. the
     * in-memory test double) may treat this as a no-op.
     */
    void lockProjectionCursor(Long organizationId, String projectionName);

    /** @return the last outbox event id applied for the given org + projection, or 0 if none. */
    long currentCursor(Long organizationId, String projectionName);

    /** Advances the cursor for the given org + projection to {@code lastOutboxEventId} (upsert). */
    void advanceCursor(Long organizationId, String projectionName, long lastOutboxEventId);

    /** Resets the cursor for the given org + projection back to 0 so a replay reprocesses history. */
    void resetCursor(Long organizationId, String projectionName);

    // --- daily sales summary ---

    void accumulateDailySales(Long organizationId, Long storeId, LocalDate businessDate, String currency,
                              long saleCountDelta, BigDecimal grossDelta, BigDecimal discountDelta,
                              BigDecimal taxDelta, BigDecimal netDelta);

    void clearDailySales(Long organizationId);

    List<ReportingReadModelDto.DailySalesRow> findDailySales(Long organizationId, LocalDate from, LocalDate to,
                                                             int offset, int limit);

    // --- sales by product ---

    void accumulateSalesByProduct(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                  Long productUnitId, BigDecimal quantityDelta, BigDecimal netDelta,
                                  BigDecimal taxDelta, BigDecimal costDelta, BigDecimal marginDelta);

    List<ReportingReadModelDto.SalesByProductRow> findSalesByProduct(Long organizationId, LocalDate from,
                                                                     LocalDate to, int offset, int limit);

    void clearSalesByProduct(Long organizationId);

    // --- tax summary ---

    void accumulateTaxSummary(Long organizationId, Long storeId, LocalDate businessDate,
                              BigDecimal taxableDelta, BigDecimal taxDelta, long documentCountDelta);

    List<ReportingReadModelDto.TaxSummaryRow> findTaxSummary(Long organizationId, LocalDate from, LocalDate to,
                                                             int offset, int limit);

    void clearTaxSummary(Long organizationId);

    // --- payment method breakdown (EPIC-D activated) ---

    void accumulatePaymentMethod(Long organizationId, Long storeId, LocalDate businessDate, String paymentMethod,
                                 long transactionCountDelta, BigDecimal amountDelta);

    List<ReportingReadModelDto.PaymentMethodRow> findPaymentMethods(Long organizationId, LocalDate from,
                                                                    LocalDate to, int offset, int limit);

    void clearPaymentMethods(Long organizationId);

    // --- inventory valuation feed (EPIC-D activated) ---

    void accumulateInventoryValuation(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                      BigDecimal quantityDelta, BigDecimal valuationDelta);

    List<ReportingReadModelDto.InventoryValuationRow> findInventoryValuation(Long organizationId, LocalDate from,
                                                                             LocalDate to, int offset, int limit);

    void clearInventoryValuation(Long organizationId);
}
