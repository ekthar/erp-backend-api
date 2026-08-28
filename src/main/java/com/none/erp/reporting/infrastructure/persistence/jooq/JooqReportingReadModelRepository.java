package com.none.erp.reporting.infrastructure.persistence.jooq;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ (DSL string API) implementation of the reporting read-model port.
 *
 * <p>BOUNDARY: every statement here references ONLY {@code reporting_*} tables. There is no
 * read of any operational table (sales, payments, inventory, products, tax_documents). The
 * {@code accumulate*} upserts add incremental measures on conflict so re-applying an event
 * stays correct, and the {@code find*} reads are org-scoped and paginated by the caller.</p>
 */
@Repository
public class JooqReportingReadModelRepository implements ReportingReadModelRepository {

    private static final String T_DAILY_SALES = "reporting_daily_sales_summary";
    private static final String T_SALES_BY_PRODUCT = "reporting_sales_by_product";
    private static final String T_TAX_SUMMARY = "reporting_tax_summary";
    private static final String T_PAYMENT_METHOD = "reporting_payment_method_breakdown";
    private static final String T_INVENTORY_VALUATION = "reporting_inventory_valuation_snapshot";
    private static final String T_CURSOR = "reporting_projection_cursor";

    private final DSLContext dsl;

    public JooqReportingReadModelRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // ------------------------------------------------------------------ cursor

    @Override
    public void lockProjectionCursor(Long organizationId, String projectionName) {
        if (organizationId == null) {
            throw new IllegalArgumentException("A target organization id is required to lock the projection cursor");
        }
        // Transaction-scoped Postgres advisory lock keyed on (org, projection). It does not require
        // the cursor row to exist yet (unlike SELECT ... FOR UPDATE) and auto-releases at COMMIT or
        // ROLLBACK. Two poller instances contending for the same (org, projection) therefore
        // serialize on this lock, so only one reads the cursor and dispatches a given batch of
        // outbox rows: the accumulating upserts stay single-applied and cannot double-count.
        long lockKey = ((long) organizationId.hashCode() << 32) | (projectionName.hashCode() & 0xffffffffL);
        dsl.execute("SELECT pg_advisory_xact_lock(?)", lockKey);
    }

    @Override
    public long currentCursor(Long organizationId, String projectionName) {
        Long value = dsl.select(field("last_outbox_event_id", Long.class))
                .from(table(T_CURSOR))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("projection_name", String.class).eq(projectionName))
                .fetchOne(0, Long.class);
        return value == null ? 0L : value;
    }

    @Override
    public void advanceCursor(Long organizationId, String projectionName, long lastOutboxEventId) {
        dsl.insertInto(table(T_CURSOR))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("projection_name", String.class), projectionName)
                .set(field("last_outbox_event_id", Long.class), lastOutboxEventId)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .onConflict(field("organization_id", Long.class), field("projection_name", String.class))
                .doUpdate()
                .set(field("last_outbox_event_id", Long.class), lastOutboxEventId)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public void resetCursor(Long organizationId, String projectionName) {
        advanceCursor(organizationId, projectionName, 0L);
    }

    // ------------------------------------------------------------ daily sales

    @Override
    public void accumulateDailySales(Long organizationId, Long storeId, LocalDate businessDate, String currency,
                                     long saleCountDelta, BigDecimal grossDelta, BigDecimal discountDelta,
                                     BigDecimal taxDelta, BigDecimal netDelta) {
        dsl.insertInto(table(T_DAILY_SALES))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("business_date", LocalDate.class), businessDate)
                .set(field("currency", String.class), currency)
                .set(field("sale_count", Long.class), saleCountDelta)
                .set(field("gross_amount", BigDecimal.class), grossDelta)
                .set(field("discount_amount", BigDecimal.class), discountDelta)
                .set(field("tax_amount", BigDecimal.class), taxDelta)
                .set(field("net_amount", BigDecimal.class), netDelta)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("currency", String.class))
                .doUpdate()
                .set(field("sale_count", Long.class), field(T_DAILY_SALES + ".sale_count", Long.class).add(saleCountDelta))
                .set(field("gross_amount", BigDecimal.class), field(T_DAILY_SALES + ".gross_amount", BigDecimal.class).add(grossDelta))
                .set(field("discount_amount", BigDecimal.class), field(T_DAILY_SALES + ".discount_amount", BigDecimal.class).add(discountDelta))
                .set(field("tax_amount", BigDecimal.class), field(T_DAILY_SALES + ".tax_amount", BigDecimal.class).add(taxDelta))
                .set(field("net_amount", BigDecimal.class), field(T_DAILY_SALES + ".net_amount", BigDecimal.class).add(netDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public void clearDailySales(Long organizationId) {
        clearOrgRows(T_DAILY_SALES, organizationId);
    }

    @Override
    public List<ReportingReadModelDto.DailySalesRow> findDailySales(Long organizationId, LocalDate from,
                                                                    LocalDate to, int offset, int limit) {
        return dsl.select(
                        field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("currency", String.class),
                        field("sale_count", Long.class), field("gross_amount", BigDecimal.class),
                        field("discount_amount", BigDecimal.class), field("tax_amount", BigDecimal.class),
                        field("net_amount", BigDecimal.class))
                .from(table(T_DAILY_SALES))
                .where(orgScope(organizationId))
                .and(dateRange(from, to))
                .orderBy(field("business_date", LocalDate.class).desc(), field("store_id", Long.class).asc())
                .limit(limit).offset(offset)
                .fetch(r -> new ReportingReadModelDto.DailySalesRow(
                        r.get("organization_id", Long.class), r.get("store_id", Long.class),
                        r.get("business_date", LocalDate.class), r.get("currency", String.class),
                        r.get("sale_count", Long.class), r.get("gross_amount", BigDecimal.class),
                        r.get("discount_amount", BigDecimal.class), r.get("tax_amount", BigDecimal.class),
                        r.get("net_amount", BigDecimal.class)));
    }

    // ------------------------------------------------------- sales by product

    @Override
    public void accumulateSalesByProduct(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                         Long productUnitId, BigDecimal quantityDelta, BigDecimal netDelta,
                                         BigDecimal taxDelta, BigDecimal costDelta, BigDecimal marginDelta) {
        dsl.insertInto(table(T_SALES_BY_PRODUCT))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("business_date", LocalDate.class), businessDate)
                .set(field("product_id", Long.class), productId)
                .set(field("product_unit_id", Long.class), productUnitId)
                .set(field("quantity", BigDecimal.class), quantityDelta)
                .set(field("net_amount", BigDecimal.class), netDelta)
                .set(field("tax_amount", BigDecimal.class), taxDelta)
                .set(field("cost_amount", BigDecimal.class), costDelta)
                .set(field("margin_amount", BigDecimal.class), marginDelta)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("product_id", Long.class),
                        field("product_unit_id", Long.class))
                .doUpdate()
                .set(field("quantity", BigDecimal.class), field(T_SALES_BY_PRODUCT + ".quantity", BigDecimal.class).add(quantityDelta))
                .set(field("net_amount", BigDecimal.class), field(T_SALES_BY_PRODUCT + ".net_amount", BigDecimal.class).add(netDelta))
                .set(field("tax_amount", BigDecimal.class), field(T_SALES_BY_PRODUCT + ".tax_amount", BigDecimal.class).add(taxDelta))
                .set(field("cost_amount", BigDecimal.class), field(T_SALES_BY_PRODUCT + ".cost_amount", BigDecimal.class).add(costDelta))
                .set(field("margin_amount", BigDecimal.class), field(T_SALES_BY_PRODUCT + ".margin_amount", BigDecimal.class).add(marginDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public void clearSalesByProduct(Long organizationId) {
        clearOrgRows(T_SALES_BY_PRODUCT, organizationId);
    }

    @Override
    public List<ReportingReadModelDto.SalesByProductRow> findSalesByProduct(Long organizationId, LocalDate from,
                                                                            LocalDate to, int offset, int limit) {
        return dsl.select(
                        field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("product_id", Long.class),
                        field("product_unit_id", Long.class), field("quantity", BigDecimal.class),
                        field("net_amount", BigDecimal.class), field("tax_amount", BigDecimal.class),
                        field("cost_amount", BigDecimal.class), field("margin_amount", BigDecimal.class))
                .from(table(T_SALES_BY_PRODUCT))
                .where(orgScope(organizationId))
                .and(dateRange(from, to))
                .orderBy(field("business_date", LocalDate.class).desc(), field("product_id", Long.class).asc())
                .limit(limit).offset(offset)
                .fetch(r -> new ReportingReadModelDto.SalesByProductRow(
                        r.get("organization_id", Long.class), r.get("store_id", Long.class),
                        r.get("business_date", LocalDate.class), r.get("product_id", Long.class),
                        r.get("product_unit_id", Long.class), r.get("quantity", BigDecimal.class),
                        r.get("net_amount", BigDecimal.class), r.get("tax_amount", BigDecimal.class),
                        r.get("cost_amount", BigDecimal.class), r.get("margin_amount", BigDecimal.class)));
    }

    // ------------------------------------------------------------ tax summary

    @Override
    public void accumulateTaxSummary(Long organizationId, Long storeId, LocalDate businessDate,
                                     BigDecimal taxableDelta, BigDecimal taxDelta, long documentCountDelta) {
        dsl.insertInto(table(T_TAX_SUMMARY))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("business_date", LocalDate.class), businessDate)
                .set(field("taxable_amount", BigDecimal.class), taxableDelta)
                .set(field("tax_amount", BigDecimal.class), taxDelta)
                .set(field("document_count", Long.class), documentCountDelta)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class))
                .doUpdate()
                .set(field("taxable_amount", BigDecimal.class), field(T_TAX_SUMMARY + ".taxable_amount", BigDecimal.class).add(taxableDelta))
                .set(field("tax_amount", BigDecimal.class), field(T_TAX_SUMMARY + ".tax_amount", BigDecimal.class).add(taxDelta))
                .set(field("document_count", Long.class), field(T_TAX_SUMMARY + ".document_count", Long.class).add(documentCountDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public void clearTaxSummary(Long organizationId) {
        clearOrgRows(T_TAX_SUMMARY, organizationId);
    }

    @Override
    public List<ReportingReadModelDto.TaxSummaryRow> findTaxSummary(Long organizationId, LocalDate from,
                                                                    LocalDate to, int offset, int limit) {
        return dsl.select(
                        field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("taxable_amount", BigDecimal.class),
                        field("tax_amount", BigDecimal.class), field("document_count", Long.class))
                .from(table(T_TAX_SUMMARY))
                .where(orgScope(organizationId))
                .and(dateRange(from, to))
                .orderBy(field("business_date", LocalDate.class).desc(), field("store_id", Long.class).asc())
                .limit(limit).offset(offset)
                .fetch(r -> new ReportingReadModelDto.TaxSummaryRow(
                        r.get("organization_id", Long.class), r.get("store_id", Long.class),
                        r.get("business_date", LocalDate.class), r.get("taxable_amount", BigDecimal.class),
                        r.get("tax_amount", BigDecimal.class), r.get("document_count", Long.class)));
    }

    // ------------------------------------------------- payment method breakdown

    @Override
    public void accumulatePaymentMethod(Long organizationId, Long storeId, LocalDate businessDate, String paymentMethod,
                                        long transactionCountDelta, BigDecimal amountDelta) {
        dsl.insertInto(table(T_PAYMENT_METHOD))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("business_date", LocalDate.class), businessDate)
                .set(field("payment_method", String.class), paymentMethod)
                .set(field("transaction_count", Long.class), transactionCountDelta)
                .set(field("amount", BigDecimal.class), amountDelta)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("payment_method", String.class))
                .doUpdate()
                .set(field("transaction_count", Long.class), field(T_PAYMENT_METHOD + ".transaction_count", Long.class).add(transactionCountDelta))
                .set(field("amount", BigDecimal.class), field(T_PAYMENT_METHOD + ".amount", BigDecimal.class).add(amountDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public void clearPaymentMethods(Long organizationId) {
        clearOrgRows(T_PAYMENT_METHOD, organizationId);
    }

    @Override
    public List<ReportingReadModelDto.PaymentMethodRow> findPaymentMethods(Long organizationId, LocalDate from,
                                                                           LocalDate to, int offset, int limit) {
        return dsl.select(
                        field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("payment_method", String.class),
                        field("transaction_count", Long.class), field("amount", BigDecimal.class))
                .from(table(T_PAYMENT_METHOD))
                .where(orgScope(organizationId))
                .and(dateRange(from, to))
                .orderBy(field("business_date", LocalDate.class).desc(), field("payment_method", String.class).asc())
                .limit(limit).offset(offset)
                .fetch(r -> new ReportingReadModelDto.PaymentMethodRow(
                        r.get("organization_id", Long.class), r.get("store_id", Long.class),
                        r.get("business_date", LocalDate.class), r.get("payment_method", String.class),
                        r.get("transaction_count", Long.class), r.get("amount", BigDecimal.class)));
    }

    // ----------------------------------------------------- inventory valuation

    @Override
    public void accumulateInventoryValuation(Long organizationId, Long storeId, LocalDate businessDate, Long productId,
                                             BigDecimal quantityDelta, BigDecimal valuationDelta) {
        dsl.insertInto(table(T_INVENTORY_VALUATION))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("business_date", LocalDate.class), businessDate)
                .set(field("product_id", Long.class), productId)
                .set(field("quantity_delta", BigDecimal.class), quantityDelta)
                .set(field("valuation_delta", BigDecimal.class), valuationDelta)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("product_id", Long.class))
                .doUpdate()
                .set(field("quantity_delta", BigDecimal.class), field(T_INVENTORY_VALUATION + ".quantity_delta", BigDecimal.class).add(quantityDelta))
                .set(field("valuation_delta", BigDecimal.class), field(T_INVENTORY_VALUATION + ".valuation_delta", BigDecimal.class).add(valuationDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .execute();
    }

    @Override
    public List<ReportingReadModelDto.InventoryValuationRow> findInventoryValuation(Long organizationId, LocalDate from,
                                                                                    LocalDate to, int offset, int limit) {
        return dsl.select(
                        field("organization_id", Long.class), field("store_id", Long.class),
                        field("business_date", LocalDate.class), field("product_id", Long.class),
                        field("quantity_delta", BigDecimal.class), field("valuation_delta", BigDecimal.class))
                .from(table(T_INVENTORY_VALUATION))
                .where(orgScope(organizationId))
                .and(dateRange(from, to))
                .orderBy(field("business_date", LocalDate.class).desc(), field("product_id", Long.class).asc())
                .limit(limit).offset(offset)
                .fetch(r -> new ReportingReadModelDto.InventoryValuationRow(
                        r.get("organization_id", Long.class), r.get("store_id", Long.class),
                        r.get("business_date", LocalDate.class), r.get("product_id", Long.class),
                        r.get("quantity_delta", BigDecimal.class), r.get("valuation_delta", BigDecimal.class)));
    }

    @Override
    public void clearInventoryValuation(Long organizationId) {
        clearOrgRows(T_INVENTORY_VALUATION, organizationId);
    }

    // --------------------------------------------------------------- helpers

    /**
     * Deletes ALL derived rows for one org from a single {@code reporting_*} read-model table.
     * Used by the rebuild path before an outbox replay so accumulating upserts start from zero.
     * A concrete (non-null) org id is required: rebuild is always tenant-scoped, never a blanket
     * cross-tenant wipe.
     */
    private void clearOrgRows(String readModelTable, Long organizationId) {
        if (organizationId == null) {
            throw new IllegalArgumentException("A target organization id is required to clear reporting read-model rows");
        }
        dsl.deleteFrom(table(readModelTable))
                .where(field("organization_id", Long.class).eq(organizationId))
                .execute();
    }

    /** Org scope: a null organization id means a superadmin cross-tenant read (no org filter). */
    private Condition orgScope(Long organizationId) {
        return organizationId == null ? noCondition() : field("organization_id", Long.class).eq(organizationId);
    }

    private Condition dateRange(LocalDate from, LocalDate to) {
        Field<LocalDate> businessDate = field("business_date", LocalDate.class);
        return businessDate.between(from, to);
    }
}
