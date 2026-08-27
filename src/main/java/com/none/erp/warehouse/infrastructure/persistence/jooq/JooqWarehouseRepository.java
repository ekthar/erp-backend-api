package com.none.erp.warehouse.infrastructure.persistence.jooq;

import com.none.erp.warehouse.domain.exception.WarehouseExceptions;
import com.none.erp.warehouse.domain.model.Warehouse;
import com.none.erp.warehouse.domain.repository.WarehouseRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqWarehouseRepository implements WarehouseRepository {

    private final DSLContext dsl;

    public JooqWarehouseRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Warehouse> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("warehouses"))
                .where(field("id", Long.class).eq(id))
                .and(organizationWarehouseCondition(field("store_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToWarehouse);
    }

    @Override
    public List<Warehouse> findAll(Long organizationId, Long storeId, int limit, int offset) {
        Condition condition = organizationWarehouseCondition(
                field("store_id", Long.class),
                organizationId
        );

        if (storeId != null) {
            condition = condition.and(field("store_id", Long.class).eq(storeId));
        }

        return dsl.selectFrom(table("warehouses"))
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToWarehouse);
    }

    @Override
    public long count(Long organizationId, Long storeId) {
        Condition condition = organizationWarehouseCondition(
                field("store_id", Long.class),
                organizationId
        );

        if (storeId != null) {
            condition = condition.and(field("store_id", Long.class).eq(storeId));
        }

        Long count = dsl.selectCount()
                .from(table("warehouses"))
                .where(condition)
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public boolean storeExists(Long storeId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("stores"))
                        .where(field("id", Long.class).eq(storeId))
                        .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    @Override
    public boolean existsByCodeAndStoreId(String code, Long storeId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("warehouses"))
                        .where(field("store_id", Long.class).eq(storeId))
                        .and(field("code", String.class).eq(code))
        );
    }

    @Override
    public Warehouse create(Warehouse warehouse) {
        try {
            Record inserted = dsl.insertInto(table("warehouses"))
                    .set(field("store_id"), warehouse.getStoreId())
                    .set(field("code"), warehouse.getCode())
                    .set(field("name"), warehouse.getName())
                    .set(field("warehouse_type"), warehouse.getWarehouseType())
                    .set(field("is_stock_warehouse"), warehouse.isStockWarehouse())
                    .set(field("allow_negative_stock"), warehouse.allowsNegativeStock())
                    .set(field("is_active"), warehouse.isActive())
                    .set(field("version"), warehouse.getVersion())
                    .set(field("created_at"), warehouse.getCreatedAt())
                    .set(field("updated_at"), warehouse.getUpdatedAt())
                    .set(field("created_by"), warehouse.getCreatedBy())
                    .set(field("updated_by"), warehouse.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Warehouse insert returned no row");
            }

            return new Warehouse(
                    inserted.get("id", Long.class),
                    warehouse.getStoreId(),
                    warehouse.getCode(),
                    warehouse.getName(),
                    warehouse.getWarehouseType(),
                    warehouse.isStockWarehouse(),
                    warehouse.allowsNegativeStock(),
                    warehouse.isActive(),
                    warehouse.getVersion(),
                    warehouse.getCreatedAt(),
                    warehouse.getUpdatedAt(),
                    warehouse.getCreatedBy(),
                    warehouse.getUpdatedBy()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new WarehouseExceptions.AlreadyExists(warehouse.getCode());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Warehouse> update(
            Warehouse warehouse,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("warehouses"))
                .set(field("name"), warehouse.getName())
                .set(field("warehouse_type"), warehouse.getWarehouseType())
                .set(field("is_stock_warehouse"), warehouse.isStockWarehouse())
                .set(field("allow_negative_stock"), warehouse.allowsNegativeStock())
                .set(field("is_active"), warehouse.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), warehouse.getUpdatedAt())
                .set(field("updated_by"), warehouse.getUpdatedBy())
                .where(field("id", Long.class).eq(warehouse.getId()))
                .and(organizationWarehouseCondition(field("store_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(warehouse.getId(), organizationId)
                : Optional.empty();
    }

    private Condition organizationWarehouseCondition(
            Field<Long> storeIdField,
            Long organizationId
    ) {
        return storeIdField.in(
                select(field("id", Long.class))
                        .from(table("stores"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    private Warehouse mapRecordToWarehouse(Record record) {
        return new Warehouse(
                record.get("id", Long.class),
                record.get("store_id", Long.class),
                record.get("code", String.class),
                record.get("name", String.class),
                record.get("warehouse_type", String.class),
                record.get("is_stock_warehouse", Boolean.class),
                record.get("allow_negative_stock", Boolean.class),
                record.get("is_active", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class)
        );
    }

    private boolean isUniqueViolation(DataAccessException exception) {
        SQLException sqlException = findSqlException(exception);
        return sqlException != null && "23505".equals(sqlException.getSQLState());
    }

    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) {
            current = current.getCause();
        }
        return current instanceof SQLException sqlException ? sqlException : null;
    }
}
