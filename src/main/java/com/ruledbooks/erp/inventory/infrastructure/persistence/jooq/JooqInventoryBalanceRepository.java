package com.ruledbooks.erp.inventory.infrastructure.persistence.jooq;

import com.ruledbooks.erp.inventory.domain.model.InventoryBalance;
import com.ruledbooks.erp.inventory.domain.model.InventoryScope;
import com.ruledbooks.erp.inventory.domain.repository.InventoryBalanceRepository;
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
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqInventoryBalanceRepository implements InventoryBalanceRepository {

    private final DSLContext dsl;

    public JooqInventoryBalanceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<InventoryBalance> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("inventory_balances"))
                .where(field("id", Long.class).eq(id))
                .and(organizationWarehouseCondition(field("warehouse_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBalance);
    }

    @Override
    public Optional<InventoryBalance> findByKey(InventoryScope scope) {
        Condition condition = keyCondition(scope);
        return dsl.selectFrom(table("inventory_balances"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToBalance);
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
    public List<InventoryBalance> findAll(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId,
            int limit,
            int offset
    ) {
        Condition condition = organizationWarehouseCondition(
                field("warehouse_id", Long.class),
                organizationId
        ).and(field("warehouse_id", Long.class).eq(warehouseId));

        if (productId != null) {
            condition = condition.and(field("product_id", Long.class).eq(productId));
        }
        if (productBatchId != null) {
            condition = condition.and(field("product_batch_id", Long.class).eq(productBatchId));
        }
        if (productUnitId != null) {
            condition = condition.and(field("product_unit_id", Long.class).eq(productUnitId));
        }

        return dsl.selectFrom(table("inventory_balances"))
                .where(condition)
                .orderBy(field("id", Long.class).asc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToBalance);
    }

    @Override
    public long count(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId
    ) {
        Condition condition = organizationWarehouseCondition(
                field("warehouse_id", Long.class),
                organizationId
        ).and(field("warehouse_id", Long.class).eq(warehouseId));

        if (productId != null) {
            condition = condition.and(field("product_id", Long.class).eq(productId));
        }
        if (productBatchId != null) {
            condition = condition.and(field("product_batch_id", Long.class).eq(productBatchId));
        }
        if (productUnitId != null) {
            condition = condition.and(field("product_unit_id", Long.class).eq(productUnitId));
        }

        Long count = dsl.selectCount()
                .from(table("inventory_balances"))
                .where(condition)
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public void lockScope(InventoryScope scope) {
        String lockKey = scope.organizationId()
                + ":" + scope.warehouseId()
                + ":" + scope.productId()
                + ":" + scope.productBatchId()
                + ":" + scope.productUnitId();
        dsl.fetch(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                lockKey
        );
    }

    @Override
    public Optional<InventoryBalance> create(InventoryBalance balance) {
        try {
            Record inserted = dsl.insertInto(table("inventory_balances"))
                    .set(field("warehouse_id"), balance.getWarehouseId())
                    .set(field("product_id"), balance.getProductId())
                    .set(field("product_batch_id"), balance.getProductBatchId())
                    .set(field("product_unit_id"), balance.getProductUnitId())
                    .set(field("quantity"), balance.getQuantity())
                    .set(field("reserved_quantity"), balance.getReservedQuantity())
                    .set(field("version"), balance.getVersion())
                    .set(field("updated_at"), balance.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Inventory balance insert returned no row");
            }

            return Optional.of(new InventoryBalance(
                    inserted.get("id", Long.class),
                    balance.getWarehouseId(),
                    balance.getProductId(),
                    balance.getProductBatchId(),
                    balance.getProductUnitId(),
                    balance.getQuantity(),
                    balance.getReservedQuantity(),
                    balance.getVersion(),
                    balance.getUpdatedAt()
            ));
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                return Optional.empty();
            }
            throw exception;
        }
    }

    @Override
    public Optional<InventoryBalance> changeReservedQuantity(InventoryScope scope, BigDecimal delta,
                                                               boolean allowNegativeStock) {
        lockScope(scope);
        InventoryBalance current = findByKey(scope).orElse(null);
        if (current == null) {
            if (delta.signum() <= 0 || (!allowNegativeStock && delta.signum() > 0)) {
                return Optional.empty();
            }
            return create(new InventoryBalance(null, scope.warehouseId(), scope.productId(),
                    scope.productBatchId(), scope.productUnitId(), BigDecimal.ZERO, delta, 0L,
                    OffsetDateTime.now()));
        }

        Condition condition = field("id", Long.class).eq(current.getId())
                .and(field("version", Long.class).eq(current.getVersion()))
                .and(field("reserved_quantity", BigDecimal.class).add(delta).greaterOrEqual(BigDecimal.ZERO));
        if (delta.signum() > 0 && !allowNegativeStock) {
            condition = condition.and(field("quantity", BigDecimal.class)
                    .subtract(field("reserved_quantity", BigDecimal.class))
                    .subtract(delta).greaterOrEqual(BigDecimal.ZERO));
        }
        int updated = dsl.update(table("inventory_balances"))
                .set(field("reserved_quantity", BigDecimal.class),
                        field("reserved_quantity", BigDecimal.class).add(delta))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), OffsetDateTime.now())
                .where(condition)
                .execute();
        return updated == 1 ? findByKey(scope) : Optional.empty();
    }

    @Override
    public Optional<InventoryBalance> consumeReservedQuantity(InventoryScope scope, BigDecimal quantity,
                                                               boolean allowNegativeStock) {
        lockScope(scope);
        InventoryBalance current = findByKey(scope).orElse(null);
        if (current == null || quantity.signum() <= 0) {
            return Optional.empty();
        }

        Condition condition = field("id", Long.class).eq(current.getId())
                .and(field("version", Long.class).eq(current.getVersion()))
                .and(field("reserved_quantity", BigDecimal.class).greaterOrEqual(quantity));
        if (!allowNegativeStock) {
            condition = condition.and(field("quantity", BigDecimal.class).subtract(quantity)
                    .greaterOrEqual(BigDecimal.ZERO));
        }

        int updated = dsl.update(table("inventory_balances"))
                .set(field("quantity", BigDecimal.class), field("quantity", BigDecimal.class).subtract(quantity))
                .set(field("reserved_quantity", BigDecimal.class),
                        field("reserved_quantity", BigDecimal.class).subtract(quantity))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), OffsetDateTime.now())
                .where(condition)
                .execute();
        return updated == 1 ? findByKey(scope) : Optional.empty();
    }

    @Override
    public Optional<InventoryBalance> applyDelta(
            InventoryBalance balance,
            BigDecimal delta,
            Long organizationId,
            Long expectedVersion,
            boolean allowNegativeStock
    ) {
        Condition condition = field("id", Long.class).eq(balance.getId())
                .and(organizationWarehouseCondition(field("warehouse_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion));

        if (!allowNegativeStock) {
            condition = condition.and(
                    field("quantity", BigDecimal.class)
                            .add(delta)
                            .greaterOrEqual(BigDecimal.ZERO)
            );
        }

        int updated = dsl.update(table("inventory_balances"))
                .set(field("quantity", BigDecimal.class), field("quantity", BigDecimal.class).add(delta))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), OffsetDateTime.now())
                .where(condition)
                .execute();

        return updated == 1
                ? findById(balance.getId(), organizationId)
                : Optional.empty();
    }

    private Condition keyCondition(InventoryScope scope) {
        Condition condition = organizationWarehouseCondition(
                field("warehouse_id", Long.class),
                scope.organizationId()
        ).and(field("warehouse_id", Long.class).eq(scope.warehouseId()))
                .and(field("product_id", Long.class).eq(scope.productId()))
                .and(field("product_unit_id", Long.class).eq(scope.productUnitId()));

        if (scope.productBatchId() == null) {
            return condition.and(field("product_batch_id").isNull());
        }
        return condition.and(field("product_batch_id", Long.class).eq(scope.productBatchId()));
    }

    private Condition organizationWarehouseCondition(
            Field<Long> warehouseIdField,
            Long organizationId
    ) {
        return warehouseIdField.in(
                select(field("id", Long.class))
                        .from(table("warehouses"))
                        .where(field("store_id", Long.class).in(
                                select(field("id", Long.class))
                                        .from(table("stores"))
                                        .where(field("organization_id", Long.class).eq(organizationId))
                        ))
        );
    }

    private InventoryBalance mapRecordToBalance(Record record) {
        return new InventoryBalance(
                record.get("id", Long.class),
                record.get("warehouse_id", Long.class),
                record.get("product_id", Long.class),
                record.get("product_batch_id", Long.class),
                record.get("product_unit_id", Long.class),
                record.get("quantity", BigDecimal.class),
                record.get("reserved_quantity", BigDecimal.class),
                record.get("version", Long.class),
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
