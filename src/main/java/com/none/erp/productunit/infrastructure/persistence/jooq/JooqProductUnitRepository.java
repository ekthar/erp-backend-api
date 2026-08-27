package com.none.erp.productunit.infrastructure.persistence.jooq;

import com.none.erp.productunit.domain.exception.ProductUnitExceptions;
import com.none.erp.productunit.domain.model.ProductUnit;
import com.none.erp.productunit.domain.repository.ProductUnitRepository;
import org.jooq.DSLContext;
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
public class JooqProductUnitRepository implements ProductUnitRepository {

    private final DSLContext dsl;

    public JooqProductUnitRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<ProductUnit> findByIdRaw(Long id) {
        return dsl.selectFrom(table("product_units"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional()
                .map(this::mapRecordToProductUnit);
    }

    @Override
    public List<ProductUnit> findByProductId(Long productId, int limit, int offset) {
        return dsl.selectFrom(table("product_units"))
                .where(field("product_id", Long.class).eq(productId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToProductUnit);
    }

    @Override
    public long countByProductId(Long productId) {
        Long count = dsl.selectCount()
                .from(table("product_units"))
                .where(field("product_id", Long.class).eq(productId))
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
    }

    @Override
    public boolean existsByProductAndUnit(Long productId, Long unitId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("product_units"))
                        .where(field("product_id", Long.class).eq(productId))
                        .and(field("unit_id", Long.class).eq(unitId))
        );
    }

    @Override
    public Optional<ProductUnit> findBaseByProductId(Long productId) {
        return dsl.selectFrom(table("product_units"))
                .where(field("product_id", Long.class).eq(productId))
                .and(field("is_base", Boolean.class).isTrue())
                .fetchOptional()
                .map(this::mapRecordToProductUnit);
    }

    @Override
    public ProductUnit create(ProductUnit productUnit) {
        try {
            Record inserted = dsl.insertInto(table("product_units"))
                    .set(field("product_id"), productUnit.getProductId())
                    .set(field("unit_id"), productUnit.getUnitId())
                    .set(field("conversion_factor"), productUnit.getConversionFactor())
                    .set(field("is_base"), productUnit.isBase())
                    .set(field("barcode_required"), productUnit.isBarcodeRequired())
                    .set(field("version"), productUnit.getVersion())
                    .set(field("created_at"), productUnit.getCreatedAt())
                    .set(field("updated_at"), productUnit.getUpdatedAt())
                    .set(field("created_by"), productUnit.getCreatedBy())
                    .set(field("updated_by"), productUnit.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Product unit insert returned no row");
            }

            return new ProductUnit(
                    inserted.get("id", Long.class),
                    productUnit.getProductId(),
                    productUnit.getUnitId(),
                    productUnit.getConversionFactor(),
                    productUnit.isBase(),
                    productUnit.isBarcodeRequired(),
                    productUnit.getVersion(),
                    productUnit.getCreatedAt(),
                    productUnit.getUpdatedAt(),
                    productUnit.getCreatedBy(),
                    productUnit.getUpdatedBy()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new ProductUnitExceptions.AlreadyExists(
                        productUnit.getProductId(),
                        productUnit.getUnitId()
                );
            }
            throw exception;
        }
    }

    @Override
    public Optional<ProductUnit> update(ProductUnit productUnit, Long expectedVersion) {
        try {
            int updated = dsl.update(table("product_units"))
                    .set(field("conversion_factor"), productUnit.getConversionFactor())
                    .set(field("is_base"), productUnit.isBase())
                    .set(field("barcode_required"), productUnit.isBarcodeRequired())
                    .set(field("version"), field("version", Long.class).add(1L))
                    .set(field("updated_at"), productUnit.getUpdatedAt())
                    .set(field("updated_by"), productUnit.getUpdatedBy())
                    .where(field("id", Long.class).eq(productUnit.getId()))
                    .and(field("version", Long.class).eq(expectedVersion))
                    .execute();

            return updated == 1
                    ? findByIdRaw(productUnit.getId())
                    : Optional.empty();
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new ProductUnitExceptions.AlreadyExists(
                        productUnit.getProductId(),
                        productUnit.getUnitId()
                );
            }
            throw exception;
        }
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

    private ProductUnit mapRecordToProductUnit(Record record) {
        return new ProductUnit(
                record.get("id", Long.class),
                record.get("product_id", Long.class),
                record.get("unit_id", Long.class),
                record.get("conversion_factor", BigDecimal.class),
                record.get("is_base", Boolean.class),
                record.get("barcode_required", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class)
        );
    }
}
