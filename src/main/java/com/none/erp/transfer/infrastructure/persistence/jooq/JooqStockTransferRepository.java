package com.none.erp.transfer.infrastructure.persistence.jooq;

import com.none.erp.transfer.domain.exception.StockTransferExceptions;
import com.none.erp.transfer.domain.model.StockTransfer;
import com.none.erp.transfer.domain.model.StockTransferLine;
import com.none.erp.transfer.domain.model.StockTransferStatus;
import com.none.erp.transfer.domain.repository.StockTransferRepository;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqStockTransferRepository implements StockTransferRepository {

    private final DSLContext dsl;

    public JooqStockTransferRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<StockTransfer> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("stock_transfers"))
                .where(field("id", Long.class).eq(id))
                .and(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .fetchOptional()
                .map(record -> mapHeader(record, findLines(id, organizationId)));
    }

    @Override
    public List<StockTransfer> findAll(Long organizationId, int limit, int offset) {
        List<Record> records = dsl.selectFrom(table("stock_transfers"))
                .where(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch();

        Set<Long> ids = records.stream()
                .map(record -> record.get("id", Long.class))
                .collect(Collectors.toSet());
        Map<Long, List<StockTransferLine>> linesByTransfer = ids.isEmpty()
                ? Map.of()
                : dsl.selectFrom(table("stock_transfer_lines"))
                        .where(field("transfer_id", Long.class).in(ids))
                        .fetch()
                        .stream()
                        .collect(Collectors.groupingBy(
                                line -> line.get("transfer_id", Long.class),
                                Collectors.mapping(this::mapLine, Collectors.toList())
                        ));

        return records.stream()
                .map(record -> mapHeader(
                        record,
                        linesByTransfer.getOrDefault(record.get("id", Long.class), List.of())
                ))
                .toList();
    }

    @Override
    public long count(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("stock_transfers"))
                .where(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<StockTransfer> create(StockTransfer transfer) {
        try {
            Record inserted = dsl.insertInto(table("stock_transfers"))
                    .set(field("store_id"), transfer.getStoreId())
                    .set(field("to_store_id"), transfer.getToStoreId())
                    .set(field("from_warehouse_id"), transfer.getFromWarehouseId())
                    .set(field("to_warehouse_id"), transfer.getToWarehouseId())
                    .set(field("transfer_no"), transfer.getTransferNo())
                    .set(field("status"), transfer.getStatus())
                    .set(field("version"), transfer.getVersion())
                    .set(field("created_at"), transfer.getCreatedAt())
                    .set(field("updated_at"), transfer.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Stock transfer insert returned no row");
            }

            return Optional.of(new StockTransfer(
                    inserted.get("id", Long.class),
                    transfer.getStoreId(),
                    transfer.getToStoreId(),
                    transfer.getFromWarehouseId(),
                    transfer.getToWarehouseId(),
                    transfer.getTransferNo(),
                    transfer.getStatus(),
                    transfer.getShippedAt(),
                    transfer.getReceivedAt(),
                    transfer.getVersion(),
                    transfer.getCreatedAt(),
                    transfer.getUpdatedAt(),
                    transfer.getLines()
            ));
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new StockTransferExceptions.AlreadyExists(transfer.getTransferNo());
            }
            throw exception;
        }
    }

    @Override
    public Optional<StockTransfer> updateDraft(
            StockTransfer transfer,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("stock_transfers"))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), transfer.getUpdatedAt())
                .where(field("id", Long.class).eq(transfer.getId()))
                .and(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .and(field("status", String.class).eq(StockTransferStatus.DRAFT.code()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(transfer.getId(), organizationId)
                : Optional.empty();
    }

    @Override
    public Optional<StockTransfer> markShipped(
            Long id,
            Long organizationId,
            Long expectedVersion,
            OffsetDateTime shippedAt
    ) {
        int updated = dsl.update(table("stock_transfers"))
                .set(field("status"), StockTransferStatus.SHIPPED.code())
                .set(field("shipped_at"), shippedAt)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), shippedAt)
                .where(field("id", Long.class).eq(id))
                .and(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .and(field("status", String.class).eq(StockTransferStatus.DRAFT.code()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public Optional<StockTransfer> markReceived(
            Long id,
            Long organizationId,
            Long expectedVersion,
            OffsetDateTime receivedAt
    ) {
        int updated = dsl.update(table("stock_transfers"))
                .set(field("status"), StockTransferStatus.RECEIVED.code())
                .set(field("received_at"), receivedAt)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at"), receivedAt)
                .where(field("id", Long.class).eq(id))
                .and(organizationTransferCondition(field("store_id", Long.class), organizationId))
                .and(field("status", String.class).eq(StockTransferStatus.SHIPPED.code()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public List<StockTransferLine> findLines(Long transferId, Long organizationId) {
        return dsl.selectFrom(table("stock_transfer_lines"))
                .where(field("transfer_id", Long.class).eq(transferId))
                .and(field("transfer_id", Long.class).in(
                        select(field("id", Long.class))
                                .from(table("stock_transfers"))
                                .where(organizationTransferCondition(field("store_id", Long.class), organizationId))
                ))
                .orderBy(field("id", Long.class).asc())
                .fetch()
                .map(this::mapLine);
    }

    @Override
    public void replaceDraftLines(
            Long transferId,
            Long organizationId,
            List<StockTransferLine> lines
    ) {
        dsl.deleteFrom(table("stock_transfer_lines"))
                .where(field("transfer_id", Long.class).eq(transferId))
                .and(field("transfer_id", Long.class).in(
                        select(field("id", Long.class))
                                .from(table("stock_transfers"))
                                .where(organizationTransferCondition(field("store_id", Long.class), organizationId))
                ))
                .execute();

        for (StockTransferLine line : lines) {
            dsl.insertInto(table("stock_transfer_lines"))
                    .set(field("transfer_id"), transferId)
                    .set(field("product_id"), line.getProductId())
                    .set(field("product_batch_id"), line.getProductBatchId())
                    .set(field("product_unit_id"), line.getProductUnitId())
                    .set(field("quantity"), line.getQuantity())
                    .execute();
        }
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

    private Condition organizationTransferCondition(
            Field<Long> storeIdField,
            Long organizationId
    ) {
        return storeIdField.in(
                select(field("id", Long.class))
                        .from(table("stores"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    private StockTransfer mapHeader(Record record, List<StockTransferLine> lines) {
        return new StockTransfer(
                record.get("id", Long.class),
                record.get("store_id", Long.class),
                record.get("to_store_id", Long.class),
                record.get("from_warehouse_id", Long.class),
                record.get("to_warehouse_id", Long.class),
                record.get("transfer_no", String.class),
                record.get("status", String.class),
                record.get("shipped_at", OffsetDateTime.class),
                record.get("received_at", OffsetDateTime.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                lines
        );
    }

    private StockTransferLine mapLine(Record record) {
        return new StockTransferLine(
                record.get("id", Long.class),
                record.get("transfer_id", Long.class),
                record.get("product_id", Long.class),
                record.get("product_batch_id", Long.class),
                record.get("product_unit_id", Long.class),
                record.get("quantity", BigDecimal.class)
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
