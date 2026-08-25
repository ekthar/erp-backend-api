package com.none.erp.purchasing.infrastructure.persistence.jooq;

import com.none.erp.purchasing.domain.repository.PurchasingExportRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPurchasingExportRepository implements PurchasingExportRepository {
    private final DSLContext dsl;

    public JooqPurchasingExportRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<PurchaseOrderExportRow> findPurchaseOrders(Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = field("po.organization_id", Long.class).eq(organizationId);
        if (storeId != null) condition = condition.and(field("po.store_id", Long.class).eq(storeId));
        if (supplierId != null) condition = condition.and(field("po.supplier_id", Long.class).eq(supplierId));
        if (status != null && !status.isBlank()) condition = condition.and(field("po.status", String.class).eq(status.trim().toUpperCase()));

        return dsl.select(
                        field("po.id", Long.class), field("po.store_id", Long.class), field("po.supplier_id", Long.class),
                        field("po.warehouse_id", Long.class), field("po.order_no", String.class), field("po.order_date", LocalDate.class),
                        field("po.expected_date", LocalDate.class), field("po.status", String.class), field("po.version", Long.class),
                        field("pol.id", Long.class), field("pol.product_id", Long.class), field("pol.product_unit_id", Long.class),
                        field("pol.ordered_qty", BigDecimal.class), field("pol.received_qty", BigDecimal.class), field("pol.unit_cost", BigDecimal.class))
                .from(table("purchase_orders").as("po"))
                .leftJoin(table("purchase_order_lines").as("pol"))
                .on(field("pol.purchase_order_id", Long.class).eq(field("po.id", Long.class)))
                .where(condition)
                .orderBy(field("po.id", Long.class).asc(), field("pol.id", Long.class).asc())
                .fetch(this::map);
    }

    private PurchaseOrderExportRow map(Record record) {
        return new PurchaseOrderExportRow(
                record.get(field("po.id", Long.class)),
                record.get(field("po.store_id", Long.class)),
                record.get(field("po.supplier_id", Long.class)),
                record.get(field("po.warehouse_id", Long.class)),
                record.get(field("po.order_no", String.class)),
                record.get(field("po.order_date", LocalDate.class)),
                record.get(field("po.expected_date", LocalDate.class)),
                record.get(field("po.status", String.class)),
                record.get(field("po.version", Long.class)),
                record.get(field("pol.id", Long.class)),
                record.get(field("pol.product_id", Long.class)),
                record.get(field("pol.product_unit_id", Long.class)),
                record.get(field("pol.ordered_qty", BigDecimal.class)),
                record.get(field("pol.received_qty", BigDecimal.class)),
                record.get(field("pol.unit_cost", BigDecimal.class)));
    }
}
