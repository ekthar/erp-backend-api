package com.ruledbooks.erp.organization.infrastructure.persistence.jooq;

import com.ruledbooks.erp.organization.domain.model.Organization;
import com.ruledbooks.erp.organization.domain.repository.OrganizationRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqOrganizationRepository implements OrganizationRepository {

    private final DSLContext dsl;

    public JooqOrganizationRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Organization> findById(Long id) {
        return dsl.selectFrom(table("organizations"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional()
                .map(this::mapRecordToOrganization);
    }

    @Override
    public Optional<Organization> findByCode(String code) {
        return dsl.selectFrom(table("organizations"))
                .where(field("code", String.class).eq(code))
                .fetchOptional()
                .map(this::mapRecordToOrganization);
    }

    @Override
    public List<Organization> findAll(int limit, int offset) {
        return dsl.selectFrom(table("organizations"))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToOrganization);
    }

    @Override
    public boolean existsByCode(String code) {
        return dsl.fetchExists(
                dsl.selectFrom(table("organizations"))
                        .where(field("code", String.class).eq(code))
        );
    }

    @Override
    public Organization save(Organization organization) {
        if (organization.getId() == null) {
            Long generatedId = dsl.insertInto(table("organizations"))
                    .set(field("code"), organization.getCode())
                    .set(field("name"), organization.getName())
                    .set(field("legal_name"), organization.getLegalName())
                    .set(field("base_currency"), organization.getBaseCurrency())
                    .set(field("timezone"), organization.getTimezone())
                    .set(field("is_active"), organization.isActive())
                    .set(field("created_at"), organization.getCreatedAt())
                    .set(field("updated_at"), organization.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne()
                    .get("id", Long.class);

            return new Organization(
                    generatedId,
                    organization.getCode(),
                    organization.getName(),
                    organization.getLegalName(),
                    organization.getBaseCurrency(),
                    organization.getTimezone(),
                    organization.isActive(),
                    organization.getCreatedAt(),
                    organization.getUpdatedAt()
            );
        } else {
            dsl.update(table("organizations"))
                    .set(field("name"), organization.getName())
                    .set(field("legal_name"), organization.getLegalName())
                    .set(field("base_currency"), organization.getBaseCurrency())
                    .set(field("timezone"), organization.getTimezone())
                    .set(field("is_active"), organization.isActive())
                    .set(field("updated_at"), organization.getUpdatedAt())
                    .where(field("id", Long.class).eq(organization.getId()))
                    .execute();
            return organization;
        }
    }

    private Organization mapRecordToOrganization(Record r) {
        return new Organization(
                r.get("id", Long.class),
                r.get("code", String.class),
                r.get("name", String.class),
                r.get("legal_name", String.class),
                r.get("base_currency", String.class),
                r.get("timezone", String.class),
                r.get("is_active", Boolean.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }

    @Override
    public long count() {
        Long count = dsl.selectCount()
                .from(table("organizations"))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }
}