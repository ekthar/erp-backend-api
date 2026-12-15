package com.none.erp.organization.infrastructure.persistence.jooq;

import com.none.erp.organization.domain.model.Organization;
import com.none.erp.organization.domain.repository.OrganizationRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import org.jooq.Condition;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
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
    public Optional<Organization> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id", Long.class).eq(id);
        if (organizationId != null) {
            condition = condition.and(field("id", Long.class).eq(organizationId));
        }
        return dsl.selectFrom(table("organizations"))
                .where(condition)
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
    public ResponseDto.PageResult<Organization> findAll(Long organizationId, String search, int limit, int offset) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("id").eq(organizationId));
        }
        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("code", String.class).likeIgnoreCase(searchPattern)
                            .or(field("name", String.class).likeIgnoreCase(searchPattern))
                            .or(field("legal_name", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Organization> content = dsl.selectFrom(table("organizations"))
                .where(condition)
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToOrganization);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("organizations")).where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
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
            // V524 enforces created_by NOT NULL on organizations; the actor comes from the
            // authenticated request context (same convention as the promotion repository).
            Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
            Long generatedId = dsl.insertInto(table("organizations"))
                    .set(field("code"), organization.getCode())
                    .set(field("name"), organization.getName())
                    .set(field("legal_name"), organization.getLegalName())
                    .set(field("base_currency"), organization.getBaseCurrency())
                    .set(field("timezone"), organization.getTimezone())
                    .set(field("is_active"), organization.isActive())
                    .set(field("created_at"), organization.getCreatedAt())
                    .set(field("updated_at"), organization.getUpdatedAt())
                    .set(field("onboarding_completed_at"), organization.getOnboardingCompletedAt())
                    .set(field("created_by"), actorId)
                    .set(field("updated_by"), actorId)
                    .returning(field("id", Long.class))
                    .fetchOptional()
                    .orElseThrow(() -> new IllegalStateException("Organization insert did not return the generated id"))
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
                    organization.getUpdatedAt(),
                    organization.getOnboardingCompletedAt()
            );
        } else {
            dsl.update(table("organizations"))
                    .set(field("name"), organization.getName())
                    .set(field("legal_name"), organization.getLegalName())
                    .set(field("base_currency"), organization.getBaseCurrency())
                    .set(field("timezone"), organization.getTimezone())
                    .set(field("is_active"), organization.isActive())
                    .set(field("updated_at"), organization.getUpdatedAt())
                    .set(field("onboarding_completed_at"), organization.getOnboardingCompletedAt())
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
                r.get("updated_at", OffsetDateTime.class),
                r.get("onboarding_completed_at", OffsetDateTime.class)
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