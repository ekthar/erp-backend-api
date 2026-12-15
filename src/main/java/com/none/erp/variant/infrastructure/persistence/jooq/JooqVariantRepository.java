package com.none.erp.variant.infrastructure.persistence.jooq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.variant.domain.exception.VariantExceptions;
import com.none.erp.variant.domain.model.Variant;
import com.none.erp.variant.domain.repository.VariantRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqVariantRepository implements VariantRepository {

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public JooqVariantRepository(DSLContext dsl, ObjectMapper objectMapper) {
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<Variant> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_variants"))
                .where(field("id", Long.class).eq(id))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToVariant);
    }

    @Override
    public List<Variant> findAllByProductId(
            Long productId,
            Long organizationId,
            int limit,
            int offset
    ) {
        return dsl.selectFrom(table("product_variants"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToVariant);
    }

    @Override
    public long countByProductId(Long productId, Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("product_variants"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOne(0, Long.class);

        return count == null ? 0L : count;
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
    public boolean existsByCodeAndProductId(String variantCode, Long productId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("product_variants"))
                        .where(field("product_id", Long.class).eq(productId))
                        .and(field("variant_code", String.class).eq(variantCode))
        );
    }

    @Override
    public Variant create(Variant variant, String attributesJson) {
        try {
            Record inserted = dsl.insertInto(table("product_variants"))
                    .set(field("organization_id"), variant.getOrganizationId())
                    .set(field("product_id"), variant.getProductId())
                    .set(field("variant_code"), variant.getVariantCode())
                    .set(field("name"), variant.getName())
                    .set(field("attributes_json", JSON.class), toJson(attributesJson))
                    .set(field("is_active"), variant.isActive())
                    .set(field("version"), variant.getVersion())
                    .set(field("created_at"), variant.getCreatedAt())
                    .set(field("updated_at"), variant.getUpdatedAt())
                    .set(field("created_by"), variant.getCreatedBy())
                    .set(field("updated_by"), variant.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Variant insert returned no row");
            }

            return new Variant(
                    inserted.get("id", Long.class),
                    variant.getOrganizationId(),
                    variant.getProductId(),
                    variant.getVariantCode(),
                    variant.getName(),
                    variant.getAttributes(),
                    variant.isActive(),
                    variant.getVersion(),
                    variant.getCreatedAt(),
                    variant.getUpdatedAt(),
                    variant.getCreatedBy(),
                    variant.getUpdatedBy()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new VariantExceptions.AlreadyExists(variant.getVariantCode());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Variant> update(
            Variant variant,
            Long organizationId,
            Long expectedVersion,
            String attributesJson
    ) {
        int updated = dsl.update(table("product_variants"))
                .set(field("name"), variant.getName())
                .set(field("attributes_json", JSON.class), toJson(attributesJson))
                .set(field("is_active"), variant.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), variant.getUpdatedAt())
                .set(field("updated_by"), variant.getUpdatedBy())
                .where(field("id", Long.class).eq(variant.getId()))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(variant.getId(), organizationId)
                : Optional.empty();
    }

    private Condition organizationProductCondition(Field<Long> productIdField, Long organizationId) {
        return productIdField.in(
                select(field("id", Long.class))
                        .from(table("products"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    private JSON toJson(String value) {
        return value == null ? null : JSON.json(value);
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

    private Variant mapRecordToVariant(Record record) {
        JSON attributesJson = record.get("attributes_json", JSON.class);
        Map<String, Object> attributes = parseAttributes(attributesJson);

        return new Variant(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("product_id", Long.class),
                record.get("variant_code", String.class),
                record.get("name", String.class),
                attributes,
                record.get("is_active", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class)
        );
    }

    private Map<String, Object> parseAttributes(JSON attributesJson) {
        if (attributesJson == null) {
            return null;
        }

        try {
            return objectMapper.readValue(
                    attributesJson.data(),
                    new TypeReference<Map<String, Object>>() {
                    }
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to parse variant attributes", exception);
        }
    }
}
