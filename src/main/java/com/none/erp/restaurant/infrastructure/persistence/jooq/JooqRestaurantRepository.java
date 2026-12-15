package com.none.erp.restaurant.infrastructure.persistence.jooq;

import com.none.erp.restaurant.domain.repository.RestaurantRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqRestaurantRepository implements RestaurantRepository {

    private final DSLContext dsl;

    public JooqRestaurantRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<RestaurantTableRow> insertTable(Long organizationId, Long storeId, String tableCode,
                                                    Integer capacity) {
        Record row = dsl.insertInto(table("restaurant_tables"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("table_code", String.class), tableCode)
                .set(field("capacity", Integer.class), capacity)
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()), so the generated id is returned explicitly and the
                // row reloaded.
                .returning(field("id", Long.class))
                .fetchOne();
        return row == null ? Optional.empty() : findTable(row.get(field("id", Long.class)), organizationId);
    }

    @Override
    public boolean tableExistsInOrganization(Long tableId, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(tableId))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public Long findTableStoreId(Long tableId) {
        Record row = dsl.select(field("store_id", Long.class))
                .from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(tableId))
                .fetchOne();
        return row == null ? null : row.get("store_id", Long.class);
    }

    @Override
    public Optional<String> findTableStatus(Long tableId, Long organizationId) {
        return dsl.select(field("status", String.class))
                .from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(tableId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(field("status", String.class));
    }

    @Override
    public Optional<String> findOrderStatus(Long orderId, Long organizationId) {
        return dsl.select(field("status", String.class))
                .from(table("restaurant_orders"))
                .where(field("id", Long.class).eq(orderId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(field("status", String.class));
    }

    @Override
    public Long nextOrderNumber() {
        Long value = dsl.select(field("nextval('restaurant_order_number_seq')", Long.class))
                .fetchOne(0, Long.class);
        if (value == null) {
            throw new IllegalStateException("restaurant_order_number_seq returned no value");
        }
        return value;
    }

    @Override
    public Optional<RestaurantOrderRow> insertOrder(Long organizationId, Long storeId, Long tableId,
                                                    String orderNo, BigDecimal total, OffsetDateTime openedAt,
                                                    Long createdBy) {
        Record row = dsl.insertInto(table("restaurant_orders"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("table_id", Long.class), tableId)
                .set(field("order_no", String.class), orderNo)
                .set(field("token_no", String.class), orderNo)
                .set(field("total", BigDecimal.class), total)
                .set(field("opened_at", OffsetDateTime.class), openedAt)
                .set(field("created_by", Long.class), createdBy)
                .returning(field("id", Long.class))
                .fetchOne();
        return row == null ? Optional.empty() : findOrder(row.get(field("id", Long.class)), organizationId);
    }

    @Override
    public Optional<RestaurantOrderRow> updateOrderStatus(Long id, Long organizationId, String status,
                                                          OffsetDateTime updatedAt) {
        Record row = dsl.update(table("restaurant_orders"))
                .set(field("status", String.class), status)
                .set(field("updated_at"), updatedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .returning(field("id", Long.class))
                .fetchOne();
        return row == null ? Optional.empty() : findOrder(row.get(field("id", Long.class)), organizationId);
    }

    @Override
    public void updateTableStatus(Long tableId, Long organizationId, String status) {
        dsl.update(table("restaurant_tables"))
                .set(field("status", String.class), status)
                .where(field("id", Long.class).eq(tableId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute();
    }

    private Optional<RestaurantTableRow> findTable(Long id, Long organizationId) {
        return dsl.select()
                .from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::toTableRow);
    }

    private Optional<RestaurantOrderRow> findOrder(Long id, Long organizationId) {
        return dsl.select()
                .from(table("restaurant_orders"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::toOrderRow);
    }

    private RestaurantTableRow toTableRow(Record record) {
        return new RestaurantTableRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("table_code", String.class),
                record.get("store_id", Long.class),
                record.get("capacity", Integer.class),
                record.get("status", String.class));
    }

    private RestaurantOrderRow toOrderRow(Record record) {
        return new RestaurantOrderRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("table_id", Long.class),
                record.get("order_no", String.class),
                record.get("status", String.class),
                record.get("total", BigDecimal.class));
    }
}
