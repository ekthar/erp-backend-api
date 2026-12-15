package com.none.erp.organization.businessunit.infrastructure.persistence.jooq;

import com.none.erp.organization.businessunit.domain.model.BusinessUnit;
import com.none.erp.organization.businessunit.domain.repository.BusinessUnitRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation over the V567 {@code business_units} table (untyped columns,
 * module convention). The guards read the {@code stores} table (a SHARED_REFERENCE
 * table — cross-module READ allowed by design for multi-tenant scoping) and the
 * {@code parent_id} self-reference of business_units itself.
 */
@Repository
public class JooqBusinessUnitRepository implements BusinessUnitRepository {

    private static final Table<Record> BUSINESS_UNITS = table("business_units");
    private static final Table<Record> STORES = table("stores");

    private final DSLContext dsl;

    public JooqBusinessUnitRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public BusinessUnit insert(BusinessUnit unit) {
        OffsetDateTime now = OffsetDateTime.now();
        Long generatedId = dsl.insertInto(BUSINESS_UNITS)
                .set(field("organization_id"), unit.getOrganizationId())
                .set(field("code"), unit.getCode())
                .set(field("name"), unit.getName())
                .set(field("parent_id"), unit.getParentId())
                .set(field("is_active"), unit.isActive())
                .set(field("version"), 0L)
                .set(field("created_by"), unit.getCreatedBy())
                .set(field("updated_by"), unit.getUpdatedBy())
                .set(field("created_at"), now)
                .set(field("updated_at"), now)
                .returning(field("id", Long.class))
                .fetchOptional()
                .orElseThrow(() -> new IllegalStateException("Business unit insert did not return the generated id"))
                .get("id", Long.class);

        return new BusinessUnit(
                generatedId,
                unit.getOrganizationId(),
                unit.getCode(),
                unit.getName(),
                unit.getParentId(),
                unit.isActive(),
                0L,
                unit.getCreatedBy(),
                unit.getUpdatedBy(),
                now,
                now
        );
    }

    @Override
    public Optional<BusinessUnit> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id", Long.class).eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id", Long.class).eq(organizationId));
        }
        return dsl.selectFrom(BUSINESS_UNITS)
                .where(condition)
                .fetchOptional(this::mapRecord);
    }

    @Override
    public boolean existsByCodeAndOrganizationId(String code, Long organizationId) {
        Condition condition = field("code", String.class).eq(code);
        if (organizationId != null) {
            condition = condition.and(field("organization_id", Long.class).eq(organizationId));
        }
        return dsl.fetchExists(dsl.selectOne().from(BUSINESS_UNITS).where(condition));
    }

    @Override
    public ResponseDto.PageResult<BusinessUnit> findAll(Long organizationId, String search, int limit, int offset) {
        Condition condition = noCondition();
        if (organizationId != null) {
            condition = condition.and(field("organization_id", Long.class).eq(organizationId));
        }
        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("code", String.class).likeIgnoreCase(searchPattern)
                            .or(field("name", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<BusinessUnit> content = dsl.selectFrom(BUSINESS_UNITS)
                .where(condition)
                .orderBy(field("id", Long.class).asc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecord);

        long totalElements = dsl.fetchCount(dsl.select(field("id")).from(BUSINESS_UNITS).where(condition));

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public List<BusinessUnit> findAllByOrganizationId(Long organizationId) {
        Condition condition = noCondition();
        if (organizationId != null) {
            condition = condition.and(field("organization_id", Long.class).eq(organizationId));
        }
        return dsl.selectFrom(BUSINESS_UNITS)
                .where(condition)
                .orderBy(field("id", Long.class).asc())
                .fetch(this::mapRecord);
    }

    @Override
    public Optional<BusinessUnit> updateDetails(BusinessUnit unit, Long expectedVersion) {
        int updated = dsl.update(BUSINESS_UNITS)
                .set(field("name"), unit.getName())
                .set(field("parent_id"), unit.getParentId())
                .set(field("is_active"), unit.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by"), unit.getUpdatedBy())
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(unit.getId()))
                .and(field("organization_id", Long.class).eq(unit.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findByIdAndOrganizationId(unit.getId(), unit.getOrganizationId()) : Optional.empty();
    }

    @Override
    public Optional<BusinessUnit> updateStatus(Long id, Long organizationId, boolean active, Long updatedBy,
                                               Long expectedVersion) {
        int updated = dsl.update(BUSINESS_UNITS)
                .set(field("is_active"), active)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by"), updatedBy)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findByIdAndOrganizationId(id, organizationId) : Optional.empty();
    }

    @Override
    public boolean deleteByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id", Long.class).eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id", Long.class).eq(organizationId));
        }
        return dsl.deleteFrom(BUSINESS_UNITS).where(condition).execute() == 1;
    }

    @Override
    public long countStoresReferencing(Long businessUnitId) {
        Long count = dsl.selectCount()
                .from(STORES)
                .where(field("business_unit_id", Long.class).eq(businessUnitId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countActiveStores(Long businessUnitId) {
        Long count = dsl.selectCount()
                .from(STORES)
                .where(field("business_unit_id", Long.class).eq(businessUnitId))
                .and(field("is_active", Boolean.class).eq(true))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public long countChildUnits(Long businessUnitId) {
        Long count = dsl.selectCount()
                .from(BUSINESS_UNITS)
                .where(field("parent_id", Long.class).eq(businessUnitId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    private BusinessUnit mapRecord(Record r) {
        return new BusinessUnit(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("code", String.class),
                r.get("name", String.class),
                r.get("parent_id", Long.class),
                Boolean.TRUE.equals(r.get("is_active", Boolean.class)),
                r.get("version", Long.class),
                r.get("created_by", Long.class),
                r.get("updated_by", Long.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }
}
