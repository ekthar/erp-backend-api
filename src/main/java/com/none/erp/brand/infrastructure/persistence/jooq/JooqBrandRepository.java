package com.none.erp.brand.infrastructure.persistence.jooq;

import com.none.erp.brand.domain.exception.BrandExceptions;
import com.none.erp.brand.domain.model.Brand;
import com.none.erp.brand.domain.repository.BrandRepository;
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
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.lower;
@Repository
public class JooqBrandRepository implements BrandRepository {

    private final DSLContext dsl;

    public JooqBrandRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Brand> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("brands"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToBrand);
    }

    @Override
    public List<Brand> findAllByOrganizationId(Long organizationId, int limit, int offset, String search) {
        return dsl.selectFrom(table("brands"))
                .where(buildFilter(organizationId, search))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToBrand);
    }

    @Override
    public long countByOrganizationId(Long organizationId, String search) {
        Long count = dsl.selectCount()
                .from(table("brands"))
                .where(buildFilter(organizationId, search))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByNameAndOrganizationId(String name, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("brands"))
                        .where(field("organization_id", Long.class).eq(organizationId))
                        .and(field("name", String.class).eq(name))
        );
    }

    @Override
    public Brand create(Brand brand) {
        try {
            Record inserted = dsl.insertInto(table("brands"))
                    .set(field("organization_id"), brand.getOrganizationId())
                    .set(field("name"), brand.getName())
                    .set(field("is_active"), brand.isActive())
                    .set(field("version"), brand.getVersion())
                    .set(field("created_at"), brand.getCreatedAt())
                    .set(field("updated_at"), brand.getUpdatedAt())
                    .set(field("created_by"), brand.getCreatedBy())
                    .set(field("updated_by"), brand.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Brand insert returned no row");
            }

            return new Brand(
                    inserted.get("id", Long.class),
                    brand.getOrganizationId(),
                    brand.getName(),
                    brand.isActive(),
                    brand.getVersion(),
                    brand.getCreatedAt(),
                    brand.getUpdatedAt(),
                    brand.getCreatedBy(),
                    brand.getUpdatedBy()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new BrandExceptions.AlreadyExists(brand.getName());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Brand> update(Brand brand, Long expectedVersion) {
        int updated = dsl.update(table("brands"))
                .set(field("name"), brand.getName())
                .set(field("is_active"), brand.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), brand.getUpdatedAt())
                .set(field("updated_by"), brand.getUpdatedBy())
                .where(field("id", Long.class).eq(brand.getId()))
                .and(field("organization_id", Long.class).eq(brand.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        if (updated != 1) {
            return Optional.empty();
        }

        return findByIdAndOrganizationId(brand.getId(), brand.getOrganizationId());
    }

    private Condition buildFilter(Long organizationId, String search) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            condition = condition.and(lower(field("name", String.class)).like(pattern.toLowerCase()));
        }

        return condition;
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

    private Brand mapRecordToBrand(Record record) {
        return new Brand(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("name", String.class),
                record.get("is_active", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class)
        );
    }
}