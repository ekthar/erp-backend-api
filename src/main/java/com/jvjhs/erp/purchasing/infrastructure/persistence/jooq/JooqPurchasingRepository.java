package com.jvjhs.erp.purchasing.infrastructure.persistence.jooq;

import com.jvjhs.erp.purchasing.domain.model.PurchaseOrder;
import com.jvjhs.erp.purchasing.domain.model.PurchaseOrderLine;
import com.jvjhs.erp.purchasing.domain.repository.PurchasingRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPurchasingRepository implements PurchasingRepository {

    private static final Table<Record> PURCHASE_ORDERS = table("purchase_orders");
    private static final Table<Record> PURCHASE_ORDER_LINES = table("purchase_order_lines");
    private static final Table<Record> PARTIES = table("parties");
    private static final Table<Record> STORES = table("stores");

    private final DSLContext dsl;

    public JooqPurchasingRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean supplierBelongsToOrganization(Long organizationId, Long supplierId) {
        return dsl.fetchExists(selectOne()
                .from(PARTIES)
                .where(field("parties.id", Long.class).eq(supplierId))
                .and(field("parties.organization_id", Long.class).eq(organizationId))
                .and(field("parties.party_type", String.class).eq("SUPPLIER")));
    }

    @Override
    public boolean storeBelongsToOrganization(Long organizationId, Long storeId) {
        return dsl.fetchExists(selectOne()
                .from(STORES)
                .where(field("id", Long.class).eq(storeId))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public boolean warehouseBelongsToStore(Long organizationId, Long storeId, Long warehouseId) {
        return dsl.fetchExists(selectOne()
                .from(table("warehouses").as("w"))
                .join(table("stores").as("s"))
                .on(field("w.store_id", Long.class).eq(field("s.id", Long.class)))
                .where(field("w.id", Long.class).eq(warehouseId))
                .and(field("w.store_id", Long.class).eq(storeId))
                .and(field("s.organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public boolean productBelongsToOrganization(Long organizationId, Long productId) {
        return dsl.fetchExists(selectOne()
                .from(table("products"))
                .where(field("id", Long.class).eq(productId))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public boolean productUnitBelongsToProduct(Long organizationId, Long productId, Long productUnitId) {
        return dsl.fetchExists(selectOne()
                .from(table("product_units").as("pu"))
                .join(table("products").as("p"))
                .on(field("pu.product_id", Long.class).eq(field("p.id", Long.class)))
                .where(field("pu.id", Long.class).eq(productUnitId))
                .and(field("pu.product_id", Long.class).eq(productId))
                .and(field("p.organization_id", Long.class).eq(organizationId)));
    }

    @Override
    @Transactional
    public String nextOrderNumber(Long organizationId, Long storeId, String financialYear) {
        dsl.insertInto(table("purchase_order_sequences"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("financial_year", String.class), financialYear)
                .set(field("next_sequence", Long.class), 1L)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class), field("financial_year", String.class))
                .doNothing()
                .execute();

        Record sequence = dsl.select(field("next_sequence", Long.class))
                .from(table("purchase_order_sequences"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("store_id", Long.class).eq(storeId))
                .and(field("financial_year", String.class).eq(financialYear))
                .forUpdate()
                .fetchOne();
        if (sequence == null) {
            throw new IllegalStateException("Purchase-order sequence is unavailable");
        }

        Long number = sequence.get(field("next_sequence", Long.class));
        dsl.update(table("purchase_order_sequences"))
                .set(field("next_sequence", Long.class), number + 1)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("store_id", Long.class).eq(storeId))
                .and(field("financial_year", String.class).eq(financialYear))
                .execute();
        return "PO-" + financialYear + "-" + String.format("%06d", number);
    }

    @Override
    @Transactional
    public PurchaseOrder create(PurchaseOrder order) {
        Record inserted = dsl.insertInto(PURCHASE_ORDERS)
                .set(field("organization_id", Long.class), order.organizationId())
                .set(field("store_id", Long.class), order.storeId())
                .set(field("supplier_id", Long.class), order.supplierId())
                .set(field("warehouse_id", Long.class), order.warehouseId())
                .set(field("order_no", String.class), order.orderNo())
                .set(field("order_date", LocalDate.class), order.orderDate())
                .set(field("expected_date", LocalDate.class), order.expectedDate())
                .set(field("status", String.class), "DRAFT")
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (inserted == null) {
            throw new IllegalStateException("Purchase order was not created");
        }

        Long orderId = inserted.get(field("id", Long.class));
        for (PurchaseOrderLine line : order.lines()) {
            dsl.insertInto(PURCHASE_ORDER_LINES)
                    .set(field("purchase_order_id", Long.class), orderId)
                    .set(field("product_id", Long.class), line.productId())
                    .set(field("product_unit_id", Long.class), line.productUnitId())
                    .set(field("ordered_qty", BigDecimal.class), line.orderedQty())
                    .set(field("unit_cost", BigDecimal.class), line.unitCost())
                    .set(field("received_qty", BigDecimal.class), BigDecimal.ZERO)
                    .set(field("version", Long.class), 0L)
                    .execute();
        }
        return find(order.organizationId(), orderId).orElseThrow();
    }

    @Override
    @Transactional
    public boolean approve(Long organizationId, Long orderId) {
        return dsl.update(PURCHASE_ORDERS)
                .set(field("status", String.class), "APPROVED")
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(orderId))
                .and(field("status", String.class).eq("DRAFT"))
                .execute() == 1;
    }

    @Override
    public Optional<PurchaseOrder> find(Long organizationId, Long orderId) {
        return dsl.select()
                .from(PURCHASE_ORDERS)
                .where(field("purchase_orders.organization_id", Long.class).eq(organizationId))
                .and(field("purchase_orders.id", Long.class).eq(orderId))
                .fetchOptional(record -> {
                    Long id = record.get(field("purchase_orders.id", Long.class));
                    List<PurchaseOrderLine> lines = dsl.select()
                            .from(PURCHASE_ORDER_LINES)
                            .where(field("purchase_order_id", Long.class).eq(id))
                            .fetch(line -> new PurchaseOrderLine(
                                    line.get(field("id", Long.class)),
                                    id,
                                    line.get(field("product_id", Long.class)),
                                    line.get(field("product_unit_id", Long.class)),
                                    line.get(field("ordered_qty", BigDecimal.class)),
                                    line.get(field("received_qty", BigDecimal.class)),
                                    line.get(field("unit_cost", BigDecimal.class))));
                    return new PurchaseOrder(
                            id,
                            organizationId,
                            record.get(field("purchase_orders.store_id", Long.class)),
                            record.get(field("purchase_orders.supplier_id", Long.class)),
                            record.get(field("purchase_orders.warehouse_id", Long.class)),
                            record.get(field("purchase_orders.order_no", String.class)),
                            record.get(field("purchase_orders.status", String.class)),
                            record.get(field("purchase_orders.version", Long.class)),
                            record.get(field("purchase_orders.order_date", LocalDate.class)),
                            record.get(field("purchase_orders.expected_date", LocalDate.class)),
                            lines);
                });
    }
}
