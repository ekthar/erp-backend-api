package com.none.erp.adjustment.infrastructure.persistence.jooq;

import com.none.erp.adjustment.domain.exception.StockAdjustmentExceptions;
import com.none.erp.adjustment.domain.model.AdjustmentStatus;
import com.none.erp.adjustment.domain.model.StockAdjustment;
import com.none.erp.adjustment.domain.model.StockAdjustmentLine;
import com.none.erp.adjustment.domain.repository.StockAdjustmentRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqStockAdjustmentRepository implements StockAdjustmentRepository {

    private final DSLContext dsl;

    public JooqStockAdjustmentRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<StockAdjustment> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("stock_adjustments"))
                .where(field("id", Long.class).eq(id))
                .and(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                .fetchOptional()
                .map(record -> mapHeader(record, findLines(id, organizationId)));
    }

    @Override
    public List<StockAdjustment> findAll(Long organizationId, int limit, int offset) {
        List<Record> records = dsl.selectFrom(table("stock_adjustments"))
                .where(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch();

        Set<Long> ids = records.stream()
                .map(record -> record.get("id", Long.class))
                .collect(Collectors.toSet());
        Map<Long, List<StockAdjustmentLine>> linesByAdjustment = ids.isEmpty()
                ? Map.of()
                : dsl.selectFrom(table("stock_adjustment_lines"))
                        .where(field("adjustment_id", Long.class).in(ids))
                        .fetch()
                        .stream()
                        .collect(Collectors.groupingBy(
                                line -> line.get("adjustment_id", Long.class),
                                Collectors.mapping(this::mapLine, Collectors.toList())
                        ));

        return records.stream()
                .map(record -> mapHeader(
                        record,
                        linesByAdjustment.getOrDefault(record.get("id", Long.class), List.of())
                ))
                .toList();
    }

    @Override
    public long count(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("stock_adjustments"))
                .where(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<StockAdjustment> create(StockAdjustment adjustment) {
        try {
            Record inserted = dsl.insertInto(table("stock_adjustments"))
                    .set(field("store_id"), adjustment.getStoreId())
                    .set(field("warehouse_id"), adjustment.getWarehouseId())
                    .set(field("adjustment_no"), adjustment.getAdjustmentNo())
                    .set(field("reason"), adjustment.getReason())
                    .set(field("status"), adjustment.getStatus())
                    .set(field("created_by"), adjustment.getCreatedBy())
                    .set(field("version"), adjustment.getVersion())
                    .set(field("created_at"), adjustment.getCreatedAt())
                    .set(field("updated_at"), adjustment.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Stock adjustment insert returned no row");
            }

            return Optional.of(new StockAdjustment(
                    inserted.get("id", Long.class),
                    adjustment.getStoreId(),
                    adjustment.getWarehouseId(),
                    adjustment.getAdjustmentNo(),
                    adjustment.getReason(),
                    adjustment.getStatus(),
                    adjustment.getCreatedBy(),
                    adjustment.getApprovedBy(),
                    adjustment.getVersion(),
                    adjustment.getCreatedAt(),
                    adjustment.getUpdatedAt(),
                    adjustment.getLines()
            ));
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new StockAdjustmentExceptions.AlreadyExists(adjustment.getAdjustmentNo());
            }
            throw exception;
        }
    }

    @Override
    public Optional<StockAdjustment> updateDraft(
            StockAdjustment adjustment,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("stock_adjustments"))
                .set(field("reason"), adjustment.getReason())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), adjustment.getUpdatedAt())
                .where(field("id", Long.class).eq(adjustment.getId()))
                .and(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                .and(field("status", String.class).eq(AdjustmentStatus.DRAFT.code()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(adjustment.getId(), organizationId)
                : Optional.empty();
    }

    @Override
    public Optional<StockAdjustment> approve(
            Long id,
            Long organizationId,
            Long approvedBy,
            Long expectedVersion,
            OffsetDateTime approvedAt
    ) {
        int updated = dsl.update(table("stock_adjustments"))
                .set(field("status"), AdjustmentStatus.APPROVED.code())
                .set(field("approved_by"), approvedBy)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), approvedAt)
                .where(field("id", Long.class).eq(id))
                .and(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                .and(field("status", String.class).eq(AdjustmentStatus.DRAFT.code()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public List<StockAdjustmentLine> findLines(Long adjustmentId, Long organizationId) {
        return dsl.selectFrom(table("stock_adjustment_lines"))
                .where(field("adjustment_id", Long.class).eq(adjustmentId))
                .and(field("adjustment_id", Long.class).in(
                        select(field("id", Long.class))
                                .from(table("stock_adjustments"))
                                .where(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                ))
                .orderBy(field("id", Long.class).asc())
                .fetch()
                .map(this::mapLine);
    }

    @Override
    public List<StockAdjustmentLine> replaceDraftLines(
            Long adjustmentId,
            Long organizationId,
            List<StockAdjustmentLine> lines
    ) {
        dsl.deleteFrom(table("stock_adjustment_lines"))
                .where(field("adjustment_id", Long.class).eq(adjustmentId))
                .and(field("adjustment_id", Long.class).in(
                        select(field("id", Long.class))
                                .from(table("stock_adjustments"))
                                .where(organizationAdjustmentCondition(field("store_id", Long.class), organizationId))
                ))
                .execute();

        List<StockAdjustmentLine> saved = new ArrayList<>(lines.size());
        for (StockAdjustmentLine line : lines) {
            Record inserted = dsl.insertInto(table("stock_adjustment_lines"))
                    .set(field("adjustment_id"), adjustmentId)
                    .set(field("product_id"), line.getProductId())
                    .set(field("product_batch_id"), line.getProductBatchId())
                    .set(field("product_unit_id"), line.getProductUnitId())
                    .set(field("system_qty"), line.getSystemQuantity())
                    .set(field("counted_qty"), line.getCountedQuantity())
                    .set(field("variance_qty"), line.getVarianceQuantity())
                    .set(field("unit_cost"), line.getUnitCost())
                    .returning(field("id", Long.class))
                    .fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Stock adjustment line insert returned no row");
            }
            saved.add(new StockAdjustmentLine(
                    inserted.get("id", Long.class),
                    line.getAdjustmentId(),
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    line.getSystemQuantity(),
                    line.getCountedQuantity(),
                    line.getVarianceQuantity(),
                    line.getUnitCost()
            ));
        }
        return saved;
    }

    @Override
    public Long findStoreIdForWarehouse(Long warehouseId, Long organizationId) {
        return dsl.select(field("w.store_id", Long.class))
                .from(table("warehouses").as("w"))
                .join(table("stores").as("s"))
                .on(field("s.id", Long.class).eq(field("w.store_id", Long.class)))
                .where(field("w.id", Long.class).eq(warehouseId))
                .and(field("s.organization_id", Long.class).eq(organizationId))
                .fetchOptional(0, Long.class)
                .orElse(null);
    }

    private Condition organizationAdjustmentCondition(
            Field<Long> storeIdField,
            Long organizationId
    ) {
        return storeIdField.in(
                select(field("id", Long.class))
                        .from(table("stores"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    private StockAdjustment mapHeader(Record record, List<StockAdjustmentLine> lines) {
        return new StockAdjustment(
                record.get("id", Long.class),
                record.get("store_id", Long.class),
                record.get("warehouse_id", Long.class),
                record.get("adjustment_no", String.class),
                record.get("reason", String.class),
                record.get("status", String.class),
                record.get("created_by", Long.class),
                record.get("approved_by", Long.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                lines
        );
    }

    private StockAdjustmentLine mapLine(Record record) {
        return new StockAdjustmentLine(
                record.get("id", Long.class),
                record.get("adjustment_id", Long.class),
                record.get("product_id", Long.class),
                record.get("product_batch_id", Long.class),
                record.get("product_unit_id", Long.class),
                record.get("system_qty", BigDecimal.class),
                record.get("counted_qty", BigDecimal.class),
                record.get("variance_qty", BigDecimal.class),
                record.get("unit_cost", BigDecimal.class)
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
