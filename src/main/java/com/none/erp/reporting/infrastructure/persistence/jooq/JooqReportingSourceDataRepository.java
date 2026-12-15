package com.none.erp.reporting.infrastructure.persistence.jooq;

import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository;
import com.none.erp.sale.domain.model.SaleStatus;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectCount;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqReportingSourceDataRepository implements ReportingSourceDataRepository {

    private final DSLContext dsl;

    public JooqReportingSourceDataRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SalesTotals> sumSales(Long organizationId, LocalDate from, LocalDate to) {
        Record row = dsl.select(count(), sum(field("subtotal", BigDecimal.class)), sum(field("discount_amount", BigDecimal.class)),
                        sum(field("tax_amount", BigDecimal.class)), sum(field("grand_total", BigDecimal.class)))
                .from(table("sales"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("business_date", LocalDate.class).between(from, to))
                // "RETURNED" has no matching SaleStatus constant, so it stays a literal.
                .and(field("status", String.class).in(SaleStatus.COMPLETED.code(), "RETURNED"))
                .fetchOne();
        return Optional.ofNullable(row)
                .map(r -> new SalesTotals(r.get(0, Long.class), r.get(1, BigDecimal.class),
                        r.get(2, BigDecimal.class), r.get(3, BigDecimal.class), r.get(4, BigDecimal.class)));
    }

    @Override
    public List<PaymentMixRow> sumPaymentsByMethod(Long organizationId, LocalDate from, LocalDate to) {
        return dsl.select(field("pm.name", String.class), count(), sum(field("p.amount", BigDecimal.class)))
                .from(table("payments").as("p"))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("p.sale_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.business_date", LocalDate.class).between(from, to))
                .groupBy(field("pm.name", String.class)).orderBy(field("pm.name", String.class))
                .fetch(record -> new PaymentMixRow(record.get("name", String.class), record.get(1, Long.class),
                        record.get(2, BigDecimal.class)));
    }

    @Override
    public Optional<InventoryTotals> sumInventoryBalances(Long organizationId) {
        Record row = dsl.select(count().as("products"), sum(field("b.quantity", BigDecimal.class)).as("quantity"),
                        sum(field("b.reserved_quantity", BigDecimal.class)).as("reserved"))
                .from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId)).fetchOne();
        return Optional.ofNullable(row)
                .map(r -> new InventoryTotals(r.get("products", Long.class), r.get("quantity", BigDecimal.class),
                        r.get("reserved", BigDecimal.class)));
    }

    @Override
    public long countLowStockBalances(Long organizationId) {
        Long lowStockCount = dsl.selectCount().from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId))
                .and(field("b.quantity", BigDecimal.class).le(BigDecimal.ZERO)).fetchOne(0, Long.class);
        return lowStockCount == null ? 0L : lowStockCount;
    }

    @Override
    public long countBatchesExpiringBetween(Long organizationId, LocalDate from, LocalDate to) {
        Long expiringCount = dsl.selectCount().from(table("product_batches").as("pb"))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("pb.product_id", Long.class)))
                .where(field("p.organization_id", Long.class).eq(organizationId))
                .and(field("pb.expiry_date", LocalDate.class).between(from, to))
                .fetchOne(0, Long.class);
        return expiringCount == null ? 0L : expiringCount;
    }

    @Override
    public Optional<TaxDocumentTotals> sumTaxDocuments(Long organizationId, LocalDate from, LocalDate to) {
        Record row = dsl.select(count().as("documents"), sum(field("s.subtotal", BigDecimal.class)).as("taxable"),
                        sum(field("s.tax_amount", BigDecimal.class)).as("tax"))
                .from(table("tax_documents").as("td"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("td.sale_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.business_date", LocalDate.class).between(from, to)).fetchOne();
        return Optional.ofNullable(row)
                .map(r -> new TaxDocumentTotals(r.get("documents", Long.class), r.get("taxable", BigDecimal.class),
                        r.get("tax", BigDecimal.class)));
    }

    @Override
    public List<TrendPoint> salesTrend(Long organizationId, LocalDate from, LocalDate to, String periodPattern) {
        return dsl.select(field("to_char(business_date, '" + periodPattern + "')", String.class).as("period"),
                        sum(field("grand_total", BigDecimal.class)).as("total"))
                .from(table("sales"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("business_date", LocalDate.class).between(from, to))
                .and(field("status", String.class).in(SaleStatus.COMPLETED.code(), "RETURNED"))
                .groupBy(field("period", String.class))
                .orderBy(field("period", String.class).asc())
                .fetch(r -> new TrendPoint(r.get("period", String.class), r.get("total", BigDecimal.class)));
    }

    @Override
    public List<TrendPoint> purchasesTrend(Long organizationId, LocalDate from, LocalDate to, String periodPattern) {
        // purchase_invoices has no organization_id, so org scoping goes through its store.
        return dsl.select(field("to_char(pi.invoice_date, '" + periodPattern + "')", String.class).as("period"),
                        sum(field("pi.grand_total", BigDecimal.class)).as("total"))
                .from(table("purchase_invoices").as("pi"))
                .join(table("stores").as("st")).on(field("st.id", Long.class).eq(field("pi.store_id", Long.class)))
                .where(field("st.organization_id", Long.class).eq(organizationId))
                .and(field("pi.invoice_date", LocalDate.class).between(from, to))
                .groupBy(field("period", String.class))
                .orderBy(field("period", String.class).asc())
                .fetch(r -> new TrendPoint(r.get("period", String.class), r.get("total", BigDecimal.class)));
    }

    @Override
    public List<TopProductRow> topProductsBySalesValue(Long organizationId, LocalDate from, LocalDate to, int limit) {
        return dsl.select(field("p.name", String.class).as("name"),
                        sum(field("sl.net_amount", BigDecimal.class)).as("value"))
                .from(table("sale_lines").as("sl"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("sl.sale_id", Long.class)))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("sl.product_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.business_date", LocalDate.class).between(from, to))
                .and(field("s.status", String.class).in(SaleStatus.COMPLETED.code(), "RETURNED"))
                .groupBy(field("p.name", String.class))
                .orderBy(sum(field("sl.net_amount", BigDecimal.class)).desc())
                .limit(limit)
                .fetch(r -> new TopProductRow(r.get("name", String.class), r.get("value", BigDecimal.class)));
    }

    @Override
    public List<RecentSaleRow> recentSales(Long organizationId, int limit) {
        return dsl.select(field("s.sale_no", String.class).as("no"),
                        field("party.display_name", String.class).as("party"),
                        field("s.grand_total", BigDecimal.class).as("amount"),
                        field("s.status", String.class).as("status"),
                        field("s.created_at", OffsetDateTime.class).as("at"))
                .from(table("sales").as("s"))
                .leftJoin(table("parties").as("party"))
                .on(field("party.id", Long.class).eq(field("s.customer_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .orderBy(field("s.created_at", OffsetDateTime.class).desc())
                .limit(limit)
                .fetch(r -> new RecentSaleRow(r.get("no", String.class), r.get("party", String.class),
                        r.get("amount", BigDecimal.class), r.get("status", String.class),
                        r.get("at", OffsetDateTime.class)));
    }

    @Override
    public List<RecentPurchaseRow> recentPurchases(Long organizationId, int limit) {
        return dsl.select(field("pi.invoice_no", String.class).as("no"),
                        field("party.display_name", String.class).as("party"),
                        field("pi.grand_total", BigDecimal.class).as("amount"),
                        field("pi.status", String.class).as("status"),
                        field("pi.created_at", OffsetDateTime.class).as("at"))
                .from(table("purchase_invoices").as("pi"))
                .join(table("stores").as("st")).on(field("st.id", Long.class).eq(field("pi.store_id", Long.class)))
                .join(table("parties").as("party")).on(field("party.id", Long.class).eq(field("pi.supplier_id", Long.class)))
                .where(field("st.organization_id", Long.class).eq(organizationId))
                .orderBy(field("pi.created_at", OffsetDateTime.class).desc())
                .limit(limit)
                .fetch(r -> new RecentPurchaseRow(r.get("no", String.class), r.get("party", String.class),
                        r.get("amount", BigDecimal.class), r.get("status", String.class),
                        r.get("at", OffsetDateTime.class)));
    }

    @Override
    public Optional<BigDecimal> totalStockValue(Long organizationId) {
        Record row = dsl.select(sum(field("b.quantity", BigDecimal.class)
                        .multiply(field("coalesce(pb.cost_price, 0)", BigDecimal.class))).as("value"))
                .from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .leftJoin(table("product_batches").as("pb"))
                .on(field("pb.id", Long.class).eq(field("b.product_batch_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId)).fetchOne();
        return Optional.ofNullable(row).map(r -> r.get("value", BigDecimal.class));
    }

    @Override
    public List<LowStockRow> lowStockItems(Long organizationId, int limit) {
        return dsl.select(field("p.sku", String.class).as("sku"),
                        field("p.name", String.class).as("name"),
                        sum(field("b.quantity", BigDecimal.class)).as("quantity"))
                .from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("b.product_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId))
                .and(field("b.quantity", BigDecimal.class).le(BigDecimal.ZERO))
                .groupBy(field("p.sku", String.class), field("p.name", String.class))
                .orderBy(sum(field("b.quantity", BigDecimal.class)).asc())
                .limit(limit)
                .fetch(r -> new LowStockRow(r.get("sku", String.class), r.get("name", String.class),
                        r.get("quantity", BigDecimal.class)));
    }
}
