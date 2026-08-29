package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.dto.ReportingDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.selectCount;
import static org.jooq.impl.DSL.table;

@Service
public class ReportingService {
    private final DSLContext dsl;

    public ReportingService(DSLContext dsl) { this.dsl = dsl; }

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
        var row = dsl.select(count(), sum(field("subtotal", BigDecimal.class)), sum(field("discount_amount", BigDecimal.class)),
                        sum(field("tax_amount", BigDecimal.class)), sum(field("grand_total", BigDecimal.class)))
                .from(table("sales"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("business_date", LocalDate.class).between(from, to))
                .and(field("status", String.class).in("COMPLETED", "RETURNED"))
                .fetchOne();
        return new ReportingDto.SalesSummary(from, to, row == null ? 0 : row.get(0, Long.class),
                money(row == null ? null : row.get(1, BigDecimal.class)), money(row == null ? null : row.get(2, BigDecimal.class)),
                money(row == null ? null : row.get(3, BigDecimal.class)), money(row == null ? null : row.get(4, BigDecimal.class)));
    }

    private List<ReportingDto.PaymentMix> payments(Long organizationId, LocalDate from, LocalDate to) {
        return dsl.select(field("pm.name", String.class), count(), sum(field("p.amount", BigDecimal.class)))
                .from(table("payments").as("p"))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("p.sale_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.business_date", LocalDate.class).between(from, to))
                .groupBy(field("pm.name", String.class)).orderBy(field("pm.name", String.class))
                .fetch(record -> new ReportingDto.PaymentMix(record.get("name", String.class), record.get(1, Long.class),
                        money(record.get(2, BigDecimal.class))));
    }

    private ReportingDto.InventoryStatus inventory(Long organizationId) {
        var row = dsl.select(count().as("products"), sum(field("b.quantity", BigDecimal.class)).as("quantity"),
                        sum(field("b.reserved_quantity", BigDecimal.class)).as("reserved"))
                .from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId)).fetchOne();
        Long lowStockCount = dsl.selectCount().from(table("inventory_balances").as("b"))
                .join(table("warehouses").as("w")).on(field("w.id", Long.class).eq(field("b.warehouse_id", Long.class)))
                .where(field("w.organization_id", Long.class).eq(organizationId))
                .and(field("b.quantity", BigDecimal.class).le(BigDecimal.ZERO)).fetchOne(0, Long.class);
        long lowStock = lowStockCount == null ? 0L : lowStockCount;
        Long expiringCount = dsl.selectCount().from(table("product_batches").as("pb"))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("pb.product_id", Long.class)))
                .where(field("p.organization_id", Long.class).eq(organizationId))
                .and(field("pb.expiry_date", LocalDate.class).between(LocalDate.now(), LocalDate.now().plusDays(30)))
                .fetchOne(0, Long.class);
        long expiring = expiringCount == null ? 0L : expiringCount;
        return new ReportingDto.InventoryStatus(row == null ? 0 : value(row.get("products", Long.class)),
                money(row == null ? null : row.get("quantity", BigDecimal.class)),
                money(row == null ? null : row.get("reserved", BigDecimal.class)), lowStock, expiring);
    }

    private ReportingDto.TaxSummary tax(Long organizationId, LocalDate from, LocalDate to) {
        var row = dsl.select(count().as("documents"), sum(field("s.subtotal", BigDecimal.class)).as("taxable"),
                        sum(field("s.tax_amount", BigDecimal.class)).as("tax"))
                .from(table("tax_documents").as("td"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("td.sale_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.business_date", LocalDate.class).between(from, to)).fetchOne();
        return new ReportingDto.TaxSummary(from, to, money(row == null ? null : row.get("taxable", BigDecimal.class)),
                money(row == null ? null : row.get("tax", BigDecimal.class)), row == null ? 0 : value(row.get("documents", Long.class)));
    }

    private Long effectiveOrganizationId() {
        Long id = CurrentUserContext.getEffectiveOrganizationId();
        if (id == null) throw new MissingOrganizationContextException();
        return id;
    }
    private long value(Long value) { return value == null ? 0 : value; }
    private BigDecimal money(BigDecimal value) { return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value.setScale(2, RoundingMode.HALF_UP); }
}
