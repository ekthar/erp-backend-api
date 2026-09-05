package com.none.erp.location.infrastructure.persistence.jooq;

import com.none.erp.location.domain.exception.WarehouseLocationExceptions;
import com.none.erp.location.domain.model.WarehouseLocation;
import com.none.erp.location.domain.repository.WarehouseLocationRepository;
import org.jooq.Condition;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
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
public class JooqWarehouseLocationRepository implements WarehouseLocationRepository {

    private final DSLContext dsl;

    public JooqWarehouseLocationRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<WarehouseLocation> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("warehouse_locations"))
                .where(field("id", Long.class).eq(id))
                .and(organizationLocationCondition(field("warehouse_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToLocation);
    }

    @Override
    public List<WarehouseLocation> findAll(
            Long warehouseId,
            Long parentId,
            Long organizationId,
            int limit,
            int offset
    ) {
        Condition condition = organizationLocationCondition(
                field("warehouse_id", Long.class),
                organizationId
        ).and(field("warehouse_id", Long.class).eq(warehouseId));

        if (parentId != null) {
            condition = condition.and(field("parent_id", Long.class).eq(parentId));
        }

        return dsl.selectFrom(table("warehouse_locations"))
                .where(condition)
                .orderBy(field("id", Long.class).asc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToLocation);
    }

    @Override
    public long count(Long warehouseId, Long parentId, Long organizationId) {
        Condition condition = organizationLocationCondition(
                field("warehouse_id", Long.class),
                organizationId
        ).and(field("warehouse_id", Long.class).eq(warehouseId));

        if (parentId != null) {
            condition = condition.and(field("parent_id", Long.class).eq(parentId));
        }

        Long count = dsl.selectCount()
                .from(table("warehouse_locations"))
                .where(condition)
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public boolean warehouseExists(Long warehouseId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("warehouses"))
                        .where(field("id", Long.class).eq(warehouseId))
                        .and(warehouseOrganizationCondition(field("store_id", Long.class), organizationId))
        );
    }

    @Override
    public boolean parentExistsInWarehouse(Long parentId, Long warehouseId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("warehouse_locations"))
                        .where(field("id", Long.class).eq(parentId))
                        .and(field("warehouse_id", Long.class).eq(warehouseId))
                        .and(organizationLocationCondition(field("warehouse_id", Long.class), organizationId))
        );
    }

    @Override
    public boolean existsByCodeAndWarehouseId(String code, Long warehouseId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("warehouse_locations"))
                        .where(field("warehouse_id", Long.class).eq(warehouseId))
                        .and(field("code", String.class).eq(code))
        );
    }

    @Override
    public void lockOrganizationForReparenting(Long organizationId) {
        dsl.fetch(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                "warehouse-location:" + organizationId
        );
    }

    @Override
    public WarehouseLocation create(WarehouseLocation location) {
        try {
            // V524 enforces created_by NOT NULL on warehouse_locations; the actor comes from
            // the authenticated request context (same convention as the promotion repository).
            Record inserted = dsl.insertInto(table("warehouse_locations"))
                    .set(field("warehouse_id"), location.getWarehouseId())
                    .set(field("code"), location.getCode())
                    .set(field("name"), location.getName())
                    .set(field("parent_id"), location.getParentId())
                    .set(field("is_active"), location.isActive())
                    .set(field("version"), location.getVersion())
                    .set(field("created_at"), location.getCreatedAt())
                    .set(field("updated_at"), location.getUpdatedAt())
                    .set(field("created_by"), CurrentUserContext.getCurrentUserId().orElse(null))
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Warehouse location insert returned no row");
            }

            return new WarehouseLocation(
                    inserted.get("id", Long.class),
                    location.getWarehouseId(),
                    location.getCode(),
                    location.getName(),
                    location.getParentId(),
                    location.isActive(),
                    location.getVersion(),
                    location.getCreatedAt(),
                    location.getUpdatedAt()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new WarehouseLocationExceptions.AlreadyExists(location.getCode());
            }
            throw exception;
        }
    }

    @Override
    public Optional<WarehouseLocation> update(
            WarehouseLocation location,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("warehouse_locations"))
                .set(field("name"), location.getName())
                .set(field("parent_id"), location.getParentId())
                .set(field("is_active"), location.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), location.getUpdatedAt())
                .where(field("id", Long.class).eq(location.getId()))
                .and(organizationLocationCondition(field("warehouse_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(location.getId(), organizationId)
                : Optional.empty();
    }

    private Condition organizationLocationCondition(
            Field<Long> warehouseIdField,
            Long organizationId
    ) {
        return warehouseIdField.in(
                select(field("id", Long.class))
                        .from(table("warehouses"))
                        .where(warehouseOrganizationCondition(field("store_id", Long.class), organizationId))
        );
    }

    private Condition warehouseOrganizationCondition(
            Field<Long> storeIdField,
            Long organizationId
    ) {
        return storeIdField.in(
                select(field("id", Long.class))
                        .from(table("stores"))
                        .where(field("organization_id", Long.class).eq(organizationId))
        );
    }

    private WarehouseLocation mapRecordToLocation(Record record) {
        return new WarehouseLocation(
                record.get("id", Long.class),
                record.get("warehouse_id", Long.class),
                record.get("code", String.class),
                record.get("name", String.class),
                record.get("parent_id", Long.class),
                record.get("is_active", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class)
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
