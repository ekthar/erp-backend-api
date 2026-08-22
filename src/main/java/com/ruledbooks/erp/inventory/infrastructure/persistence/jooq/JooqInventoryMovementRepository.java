package com.ruledbooks.erp.inventory.infrastructure.persistence.jooq;

import com.ruledbooks.erp.inventory.domain.exception.InventoryExceptions;
import com.ruledbooks.erp.inventory.domain.model.InventoryMovement;
import com.ruledbooks.erp.inventory.domain.model.InventoryScope;
import com.ruledbooks.erp.inventory.domain.repository.InventoryMovementRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqInventoryMovementRepository implements InventoryMovementRepository {

    private final DSLContext dsl;

    public JooqInventoryMovementRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<InventoryMovement> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("inventory_movements"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::mapRecordToMovement);
    }

    @Override
    public Optional<InventoryMovement> findByIdempotencyKey(
            String idempotencyKey,
            Long organizationId
    ) {
        return dsl.selectFrom(table("inventory_movements"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("idempotency_key", String.class).eq(idempotencyKey))
                .fetchOptional()
                .map(this::mapRecordToMovement);
    }

    @Override
    public Optional<InventoryMovement> findReversalOf(
            Long originalMovementId,
            Long organizationId
    ) {
        return dsl.selectFrom(table("inventory_movements"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("reversal_of_movement_id", Long.class).eq(originalMovementId))
                .fetchOptional()
                .map(this::mapRecordToMovement);
    }

    @Override
    public List<InventoryMovement> findAll(
            Long warehouseId,
            Long productId,
            Long organizationId,
            int limit,
            int offset
    ) {
        Condition condition = field("organization_id", Long.class).eq(organizationId);

        if (warehouseId != null) {
            condition = condition.and(field("warehouse_id", Long.class).eq(warehouseId));
        }
        if (productId != null) {
            condition = condition.and(field("product_id", Long.class).eq(productId));
        }

        return dsl.selectFrom(table("inventory_movements"))
                .where(condition)
                .orderBy(field("occurred_at").desc(), field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToMovement);
    }

    @Override
    public long count(Long warehouseId, Long productId, Long organizationId) {
        Condition condition = field("organization_id", Long.class).eq(organizationId);

        if (warehouseId != null) {
            condition = condition.and(field("warehouse_id", Long.class).eq(warehouseId));
        }
        if (productId != null) {
            condition = condition.and(field("product_id", Long.class).eq(productId));
        }

        Long count = dsl.selectCount()
                .from(table("inventory_movements"))
                .where(condition)
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public List<InventoryMovement> findByReference(String referenceType, Long referenceId, Long organizationId) {
        return dsl.selectFrom(table("inventory_movements"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("reference_type", String.class).eq(referenceType))
                .and(field("reference_id", Long.class).eq(referenceId))
                .orderBy(field("id", Long.class).asc())
                .fetch()
                .map(this::mapRecordToMovement);
    }

    @Override
    public InventoryMovement create(InventoryMovement movement) {
        try {
            Record inserted = dsl.insertInto(table("inventory_movements"))
                    .set(field("organization_id"), movement.getOrganizationId())
                    .set(field("store_id"), movement.getStoreId())
                    .set(field("warehouse_id"), movement.getWarehouseId())
                    .set(field("product_id"), movement.getProductId())
                    .set(field("product_batch_id"), movement.getProductBatchId())
                    .set(field("product_unit_id"), movement.getProductUnitId())
                    .set(field("movement_type"), movement.getMovementType())
                    .set(field("quantity"), movement.getQuantity())
                    .set(field("unit_cost"), movement.getUnitCost())
                    .set(field("reference_type"), movement.getReferenceType())
                    .set(field("reference_id"), movement.getReferenceId())
                    .set(field("reversal_of_movement_id"), movement.getReversalOfMovementId())
                    .set(field("occurred_at"), movement.getOccurredAt())
                    .set(field("idempotency_key"), movement.getIdempotencyKey())
                    .set(field("created_at"), movement.getCreatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Inventory movement insert returned no row");
            }

            return new InventoryMovement(
                    inserted.get("id", Long.class),
                    movement.getOrganizationId(),
                    movement.getStoreId(),
                    movement.getWarehouseId(),
                    movement.getProductId(),
                    movement.getProductBatchId(),
                    movement.getProductUnitId(),
                    movement.getMovementType(),
                    movement.getQuantity(),
                    movement.getUnitCost(),
                    movement.getReferenceType(),
                    movement.getReferenceId(),
                    movement.getReversalOfMovementId(),
                    movement.getOccurredAt(),
                    movement.getIdempotencyKey(),
                    movement.getCreatedAt()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new InventoryExceptions.IdempotencyConflict(movement.getIdempotencyKey());
            }
            throw exception;
        }
    }

    @Override
    public boolean warehouseExists(Long warehouseId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(table("warehouses").as("w"))
                        .join(table("stores").as("s"))
                        .on(field("s.id", Long.class).eq(field("w.store_id", Long.class)))
                        .where(field("w.id", Long.class).eq(warehouseId))
                        .and(field("s.organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public boolean productExists(Long productId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("products"))
                        .where(field("id", Long.class).eq(productId))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public boolean productUnitBelongsToProduct(
            Long productUnitId,
            Long productId,
            Long organizationId
    ) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(table("product_units").as("pu"))
                        .join(table("products").as("p"))
                        .on(field("p.id", Long.class).eq(field("pu.product_id", Long.class)))
                        .where(field("pu.id", Long.class).eq(productUnitId))
                        .and(field("pu.product_id", Long.class).eq(productId))
                        .and(field("p.organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public boolean productBatchBelongsToProduct(
            Long productBatchId,
            Long productId,
            Long organizationId
    ) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(table("product_batches").as("pb"))
                        .join(table("products").as("p"))
                        .on(field("p.id", Long.class).eq(field("pb.product_id", Long.class)))
                        .where(field("pb.id", Long.class).eq(productBatchId))
                        .and(field("pb.product_id", Long.class).eq(productId))
                        .and(field("p.organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public Optional<InventoryScope> findScope(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId
    ) {
        Condition condition = field("w.id", Long.class).eq(warehouseId)
                .and(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("p.id", Long.class).eq(productId))
                .and(field("pu.id", Long.class).eq(productUnitId))
                .and(field("pu.product_id", Long.class).eq(field("p.id", Long.class)));

        var query = dsl.select(
                        field("w.store_id", Long.class),
                        field("w.allow_negative_stock", Boolean.class)
                )
                .from(table("warehouses").as("w"))
                .join(table("stores").as("s"))
                .on(field("s.id", Long.class).eq(field("w.store_id", Long.class)))
                .join(table("products").as("p"))
                .on(field("p.organization_id", Long.class).eq(field("s.organization_id", Long.class)))
                .join(table("product_units").as("pu"))
                .on(field("pu.product_id", Long.class).eq(field("p.id", Long.class)))
                .where(condition);

        return query.fetchOptional().map(record -> new InventoryScope(
                organizationId,
                record.get(0, Long.class),
                warehouseId,
                productId,
                productBatchId,
                productUnitId,
                Boolean.TRUE.equals(record.get(1, Boolean.class))
        ));
    }

    @Override
    public void lockMovement(Long movementId, Long organizationId) {
        dsl.fetch(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                organizationId + ":movement:" + movementId
        );
    }

    @Override
    public void lockIdempotencyKey(Long organizationId, String idempotencyKey) {
        dsl.fetch(
                "SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":" + idempotencyKey
        );
    }

    private InventoryMovement mapRecordToMovement(Record record) {
        return new InventoryMovement(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("store_id", Long.class),
                record.get("warehouse_id", Long.class),
                record.get("product_id", Long.class),
                record.get("product_batch_id", Long.class),
                record.get("product_unit_id", Long.class),
                record.get("movement_type", String.class),
                record.get("quantity", BigDecimal.class),
                record.get("unit_cost", BigDecimal.class),
                record.get("reference_type", String.class),
                record.get("reference_id", Long.class),
                record.get("reversal_of_movement_id", Long.class),
                record.get("occurred_at", OffsetDateTime.class),
                record.get("idempotency_key", String.class),
                record.get("created_at", OffsetDateTime.class)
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
