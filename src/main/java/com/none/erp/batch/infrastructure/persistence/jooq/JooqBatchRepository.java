package com.none.erp.batch.infrastructure.persistence.jooq;

import com.none.erp.batch.domain.exception.BatchExceptions;
import com.none.erp.batch.domain.model.Batch;
import com.none.erp.batch.domain.repository.BatchRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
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
public class JooqBatchRepository implements BatchRepository {

    private final DSLContext dsl;

    public JooqBatchRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean productExists(Long productId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("products"))
                        .where(field("id", Long.class).eq(productId))
                        .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    @Override
    public Optional<Batch> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_batches"))
                .where(field("id", Long.class).eq(id))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBatch);
    }

    @Override
    public List<Batch> findByProductId(
            Long productId,
            Long organizationId,
            int limit,
            int offset
    ) {
        return dsl.selectFrom(table("product_batches"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToBatch);
    }

    @Override
    public long countByProductId(Long productId, Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("product_batches"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public List<Batch> findAllByOrganization(
            Long organizationId,
            int limit,
            int offset
    ) {
        return dsl.selectFrom(table("product_batches"))
                .where(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToBatch);
    }

    @Override
    public long countByOrganization(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("product_batches"))
                .where(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public boolean existsByProductAndBatchNo(
            Long productId,
            Long organizationId,
            String batchNo
    ) {
        return dsl.fetchExists(
                dsl.selectFrom(table("product_batches"))
                        .where(field("product_id", Long.class).eq(productId))
                        .and(field("batch_no", String.class).eq(batchNo))
                        .and(organizationProductCondition(field("product_id", Long.class), organizationId))
        );
    }

    @Override
    public Batch create(Batch batch, Long organizationId) {
        try {
            Record inserted = dsl.insertInto(table("product_batches"))
                    .set(field("product_id"), batch.getProductId())
                    .set(field("batch_no"), batch.getBatchNo())
                    .set(field("manufacture_date"), batch.getManufactureDate())
                    .set(field("expiry_date"), batch.getExpiryDate())
                    .set(field("supplier_id"), batch.getSupplierId())
                    .set(field("cost_price"), batch.getCostPrice())
                    .set(field("mrp"), batch.getMrp())
                    .set(field("created_at"), batch.getCreatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Batch insert returned no row");
            }

            return new Batch(
                    inserted.get("id", Long.class),
                    batch.getProductId(),
                    batch.getBatchNo(),
                    batch.getManufactureDate(),
                    batch.getExpiryDate(),
                    batch.getCostPrice(),
                    batch.getMrp(),
                    batch.getSupplierId(),
                    batch.getVersion(),
                    batch.getCreatedAt()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new BatchExceptions.AlreadyExists(batch.getBatchNo());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Batch> update(
            Batch batch,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("product_batches"))
                .set(field("manufacture_date"), batch.getManufactureDate())
                .set(field("expiry_date"), batch.getExpiryDate())
                .set(field("supplier_id"), batch.getSupplierId())
                .set(field("cost_price"), batch.getCostPrice())
                .set(field("mrp"), batch.getMrp())
                .set(field("version"), batch.getVersion() + 1)
                .where(field("id", Long.class).eq(batch.getId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .execute();

        if (updated == 0) {
            return Optional.empty();
        }

        return dsl.selectFrom(table("product_batches"))
                .where(field("id", Long.class).eq(batch.getId()))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBatch);
    }

    private Condition organizationProductCondition(
            org.jooq.Field<Long> productIdField,
            Long organizationId
    ) {
        return productIdField.in(
                select(field("id", Long.class))
                        .from(table("products"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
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

    private Batch mapRecordToBatch(Record record) {
        return new Batch(
                record.get("id", Long.class),
                record.get("product_id", Long.class),
                record.get("batch_no", String.class),
                record.get("manufacture_date", java.time.LocalDate.class),
                record.get("expiry_date", java.time.LocalDate.class),
                record.get("cost_price", java.math.BigDecimal.class),
                record.get("mrp", java.math.BigDecimal.class),
                record.get("supplier_id", Long.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class)
        );
    }
}
