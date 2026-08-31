package com.none.erp.barcode.infrastructure.persistence.jooq;

import com.none.erp.barcode.domain.exception.BarcodeExceptions;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.lower;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqBarcodeRepository implements BarcodeRepository {

    private static final int IN_CLAUSE_CHUNK = 1000;

    private final DSLContext dsl;

    public JooqBarcodeRepository(DSLContext dsl) {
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
    public Optional<ProductSummary> findProductSummary(Long productId, Long organizationId) {
        return dsl.select(field("sku", String.class), field("name", String.class))
                .from(table("products"))
                .where(field("id", Long.class).eq(productId))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional(record -> new ProductSummary(
                        record.get("sku", String.class),
                        record.get("name", String.class)
                ));
    }

    @Override
    public Optional<Barcode> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_barcodes"))
                .where(field("id", Long.class).eq(id))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBarcode);
    }

    @Override
    public List<Barcode> findByProductId(Long productId, Long organizationId) {
        return dsl.selectFrom(table("product_barcodes"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("is_primary", Boolean.class).desc(), field("id", Long.class).asc())
                .fetch()
                .map(this::mapRecordToBarcode);
    }

    @Override
    public List<Barcode> findAllByOrganizationId(Long organizationId) {
        return dsl.selectFrom(table("product_barcodes"))
                .where(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("product_id", Long.class).asc(), field("id", Long.class).asc())
                .fetch()
                .map(this::mapRecordToBarcode);
    }

    @Override
    public Optional<Barcode> findByProductIdAndKind(
            Long productId,
            Long organizationId,
            String kind
    ) {
        return dsl.selectFrom(table("product_barcodes"))
                .where(field("product_id", Long.class).eq(productId))
                .and(field("barcode_type", String.class).eq(kind))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBarcode);
    }

    @Override
    public Optional<Barcode> findByValueAndOrganizationId(
            String barcode,
            Long organizationId
    ) {
        return dsl.selectFrom(table("product_barcodes"))
                .where(field("barcode", String.class).eq(barcode))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBarcode);
    }

    @Override
    public boolean existsByValue(String barcode) {
        return dsl.fetchExists(
                dsl.selectFrom(table("product_barcodes"))
                        .where(field("barcode", String.class).eq(barcode)));
    }

    @Override
    public List<String> findExistingValues(Collection<String> candidateBarcodes) {
        List<String> normalized = candidateBarcodes == null ? List.of() : candidateBarcodes.stream()
                .filter(Objects::nonNull)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
        List<String> found = new ArrayList<>();
        for (int start = 0; start < normalized.size(); start += IN_CLAUSE_CHUNK) {
            found.addAll(dsl.select(lower(field("barcode", String.class)))
                    .from(table("product_barcodes"))
                    .where(lower(field("barcode", String.class)).in(
                            normalized.subList(start, Math.min(start + IN_CLAUSE_CHUNK, normalized.size()))))
                    .fetch()
                    .map(record -> record.get(0, String.class)));
        }
        return found;
    }

    @Override
    public String nextAutoBarcode() {
        Long value = dsl.select(field("nextval('product_auto_barcode_seq')", Long.class))
                .fetchOne(0, Long.class);

        if (value == null) {
            throw new IllegalStateException("Auto barcode sequence returned no value");
        }

        return value.toString();
    }

    @Override
    public Barcode create(
            Long productId,
            String barcode,
            String kind,
            String barcodeType,
            boolean primary,
            OffsetDateTime createdAt
    ) {
        try {
            Record inserted = dsl.insertInto(table("product_barcodes"))
                    .set(field("product_id"), productId)
                    .set(field("barcode"), barcode)
                    .set(field("barcode_type"), barcodeType)
                    .set(field("is_primary"), primary)
                    .set(field("version"), 0L)
                    .set(field("created_at"), createdAt)
                    .returning(
                            field("id", Long.class),
                            field("product_variant_id", Long.class),
                            field("product_unit_id", Long.class),
                            field("version", Long.class)
                    )
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Barcode insert returned no row");
            }

            return new Barcode(
                    inserted.get("id", Long.class),
                    productId,
                    inserted.get("product_variant_id", Long.class),
                    inserted.get("product_unit_id", Long.class),
                    barcode,
                    kind,
                    barcodeType,
                    primary,
                    inserted.get("version", Long.class),
                    createdAt
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new BarcodeExceptions.AlreadyExists(barcode);
            }
            throw exception;
        }
    }

    @Override
    public Optional<Barcode> updateManual(
            Long productId,
            Long organizationId,
            String barcode,
            Long expectedVersion,
            OffsetDateTime updatedAt
    ) {
        try {
            int updated = dsl.update(table("product_barcodes"))
                    .set(field("barcode"), barcode)
                    .set(field("version"), field("version", Long.class).add(1L))
                    .where(field("product_id", Long.class).eq(productId))
                    .and(field("barcode_type", String.class).eq("MANUAL"))
                    .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                    .and(field("version", Long.class).eq(expectedVersion))
                    .execute();

            return updated == 1
                    ? findByProductIdAndKind(productId, organizationId, "MANUAL")
                    : Optional.empty();
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new BarcodeExceptions.AlreadyExists(barcode);
            }
            throw exception;
        }
    }

    @Override
    public boolean deleteManual(
            Long productId,
            Long organizationId,
            Long expectedVersion
    ) {
        return dsl.deleteFrom(table("product_barcodes"))
                .where(field("product_id", Long.class).eq(productId))
                .and(field("barcode_type", String.class).eq("MANUAL"))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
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

    private Barcode mapRecordToBarcode(Record record) {
        String barcodeType = record.get("barcode_type", String.class);
        String kind = "AUTO".equalsIgnoreCase(barcodeType) ? "AUTO" : "MANUAL";

        return new Barcode(
                record.get("id", Long.class),
                record.get("product_id", Long.class),
                record.get("product_variant_id", Long.class),
                record.get("product_unit_id", Long.class),
                record.get("barcode", String.class),
                kind,
                barcodeType,
                record.get("is_primary", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class)
        );
    }
}
