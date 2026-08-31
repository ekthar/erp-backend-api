package com.none.erp.reporting.infrastructure.persistence.jooq;

import com.none.erp.reporting.domain.repository.ReportingSourceDataRepository;
import com.none.erp.sale.domain.model.SaleStatus;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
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
}
