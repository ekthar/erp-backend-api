package com.none.erp.purchasing.infrastructure.persistence;

import com.none.erp.purchasing.infrastructure.persistence.jooq.JooqPurchasingRepository;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression test for PR issue #67-#72: {@code record.get(field("order_date", LocalDate.class))}
 * performs a raw cast, and jOOQ maps PostgreSQL {@code date} columns to {@link Date} when the
 * row type comes from runtime metadata, so every purchase-order read blew up with
 * {@code ClassCastException: java.sql.Date cannot be cast to java.time.LocalDate}.
 * The repository must read the columns through the converting
 * {@code record.get(name, LocalDate.class)} overload.
 *
 * <p>The mock record intentionally declares {@code order_date}/{@code expected_date} as
 * {@link Date} fields — exactly what the driver hands back for a {@code date} column — so the
 * old mapping threw the reported ClassCastException before this fix.
 */
class JooqPurchasingRepositoryDateMappingTest {

    @Test
    void mapsDateColumnsToLocalDateWithoutClassCastException() {
        Field<Long> id = DSL.field("id", Long.class);
        Field<Long> organizationId = DSL.field("organization_id", Long.class);
        Field<Long> storeId = DSL.field("store_id", Long.class);
        Field<Long> supplierId = DSL.field("supplier_id", Long.class);
        Field<Long> warehouseId = DSL.field("warehouse_id", Long.class);
        Field<String> orderNo = DSL.field("order_no", String.class);
        Field<String> status = DSL.field("status", String.class);
        Field<Long> version = DSL.field("version", Long.class);
        Field<Date> orderDate = DSL.field("order_date", Date.class);
        Field<Date> expectedDate = DSL.field("expected_date", Date.class);

        var record = DSL.using(SQLDialect.POSTGRES)
                .newRecord(id, organizationId, storeId, supplierId, warehouseId, orderNo, status, version, orderDate, expectedDate);
        record.set(id, 1L);
        record.set(organizationId, 42L);
        record.set(storeId, 5L);
        record.set(supplierId, 7L);
        record.set(warehouseId, 9L);
        record.set(orderNo, "PO-2026-000001");
        record.set(status, "DRAFT");
        record.set(version, 0L);
        record.set(orderDate, Date.valueOf(LocalDate.of(2026, 9, 1)));
        record.set(expectedDate, Date.valueOf(LocalDate.of(2026, 9, 15)));

        Result<Record> noLines = DSL.using(SQLDialect.POSTGRES).newResult(
                new Field<?>[] {DSL.field("id", Long.class), DSL.field("purchase_order_id", Long.class),
                        DSL.field("product_id", Long.class), DSL.field("product_unit_id", Long.class),
                        DSL.field("ordered_qty", BigDecimal.class), DSL.field("received_qty", BigDecimal.class),
                        DSL.field("unit_cost", BigDecimal.class)});

        java.util.concurrent.atomic.AtomicInteger statements = new java.util.concurrent.atomic.AtomicInteger();
        DSLContext dsl = DSL.using(new MockConnection(context -> statements.incrementAndGet() == 1
                // First executed statement: the purchase-order select...
                ? new MockResult[] { new MockResult(record) }
                // ...then the lines select, which returns no rows.
                : new MockResult[] { new MockResult(0, noLines) }));

        var order = new JooqPurchasingRepository(dsl).find(42L, 1L).orElseThrow();

        assertThat(order.orderDate()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(order.expectedDate()).isEqualTo(LocalDate.of(2026, 9, 15));
        assertThat(order.lines()).isEmpty();
    }
}
