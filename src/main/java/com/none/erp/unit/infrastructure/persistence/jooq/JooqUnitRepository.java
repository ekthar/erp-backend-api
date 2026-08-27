package com.none.erp.unit.infrastructure.persistence.jooq;

import com.none.erp.unit.domain.exception.UnitAlreadyExistsException;
import com.none.erp.unit.domain.model.Unit;
import com.none.erp.unit.domain.repository.UnitRepository;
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
public class JooqUnitRepository implements UnitRepository {

    private final DSLContext dsl;

    public JooqUnitRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Unit> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("units"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToUnit);
    }

    @Override
    public List<Unit> findAllByOrganizationId(Long organizationId, int limit, int offset, String search) {
        return dsl.selectFrom(table("units"))
                .where(buildFilter(organizationId, search))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToUnit);
    }

    @Override
    public long countByOrganizationId(Long organizationId, String search) {
        Long count = dsl.selectCount()
                .from(table("units"))
                .where(buildFilter(organizationId, search))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByCodeAndOrganizationId(String code, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("units"))
                        .where(field("organization_id", Long.class).eq(organizationId))
                        .and(field("code", String.class).eq(code))
        );
    }

    @Override
    public Unit create(Unit unit) {
        try {
            Record inserted = dsl.insertInto(table("units"))
                    .set(field("organization_id"), unit.getOrganizationId())
                    .set(field("code"), unit.getCode())
                    .set(field("name"), unit.getName())
                    .set(field("decimal_scale"), unit.getDecimalScale())
                    .set(field("version"), unit.getVersion())
                    .set(field("created_at"), unit.getCreatedAt())
                    .set(field("updated_at"), unit.getUpdatedAt())
                    .set(field("created_by"), unit.getCreatedBy())
                    .set(field("updated_by"), unit.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (inserted == null) {
                throw new IllegalStateException("Unit insert returned no row");
            }

            return new Unit(
                    inserted.get("id", Long.class),
                    unit.getOrganizationId(),
                    unit.getCode(),
                    unit.getName(),
                    unit.getDecimalScale(),
                    unit.getVersion(),
                    unit.getCreatedAt(),
                    unit.getUpdatedAt(),
                    unit.getCreatedBy(),
                    unit.getUpdatedBy()
            );
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new UnitAlreadyExistsException(unit.getCode());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Unit> update(Unit unit, Long expectedVersion) {
        int updated = dsl.update(table("units"))
                .set(field("name"), unit.getName())
                .set(field("decimal_scale"), unit.getDecimalScale())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), unit.getUpdatedAt())
                .set(field("updated_by"), unit.getUpdatedBy())
                .where(field("id", Long.class).eq(unit.getId()))
                .and(field("organization_id", Long.class).eq(unit.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        if (updated != 1) {
            return Optional.empty();
        }

        return findByIdAndOrganizationId(unit.getId(), unit.getOrganizationId());
    }

    private Condition buildFilter(Long organizationId, String search) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            condition = condition.and(
                    lower(field("code", String.class)).like(pattern.toLowerCase())
                            .or(lower(field("name", String.class)).like(pattern.toLowerCase()))
            );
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

    private Unit mapRecordToUnit(Record record) {
        return new Unit(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("code", String.class),
                record.get("name", String.class),
                record.get("decimal_scale", Integer.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class)
        );
    }
}
