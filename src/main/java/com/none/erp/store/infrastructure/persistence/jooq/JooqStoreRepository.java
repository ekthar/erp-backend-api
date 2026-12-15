package com.none.erp.store.infrastructure.persistence.jooq;

import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.store.domain.model.Store;
import com.none.erp.store.domain.repository.StoreRepository;
import org.jooq.Condition;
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
public class JooqStoreRepository implements StoreRepository {

    private final DSLContext dsl;

    public JooqStoreRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Store> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(table("stores"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToStore);
    }

    @Override
    public Optional<Store> findByCodeAndOrganizationId(String code, Long organizationId) {
        return dsl.selectFrom(table("stores"))
                .where(field("code", String.class).eq(code))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::mapRecordToStore);
    }

    @Override
    public ResponseDto.PageResult<Store> findAllByOrganizationId(Long organizationId, String search,
                                                                 Long businessUnitId, int limit, int offset) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        if (businessUnitId != null) {
            condition = condition.and(field("business_unit_id", Long.class).eq(businessUnitId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("code", String.class).likeIgnoreCase(searchPattern)
                            .or(field("name", String.class).likeIgnoreCase(searchPattern))
                            .or(field("gstin", String.class).likeIgnoreCase(searchPattern))
                            .or(field("phone", String.class).likeIgnoreCase(searchPattern))
                            .or(field("email", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Store> content = dsl.selectFrom(table("stores"))
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToStore);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("stores")).where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long countByOrganizationId(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("stores"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByCodeAndOrganizationId(String code, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("stores"))
                        .where(field("code", String.class).eq(code))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public Store save(Store store) {
        if (store.getId() == null) {
            Long generatedId = dsl.insertInto(table("stores"))
                    .set(field("organization_id"), store.getOrganizationId())
                    .set(field("code"), store.getCode())
                    .set(field("name"), store.getName())
                    .set(field("gstin"), store.getGstin())
                    .set(field("phone"), store.getPhone())
                    .set(field("email"), store.getEmail())
                    .set(field("address_id"), store.getAddressId())
                    .set(field("business_unit_id"), store.getBusinessUnitId())
                    .set(field("is_active"), store.isActive())
                    .set(field("created_at"), store.getCreatedAt())
                    .set(field("updated_at"), store.getUpdatedAt())
                    .set(field("created_by"), store.getCreatedBy())
                    .set(field("updated_by"), store.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOptional()
                    .orElseThrow(() -> new IllegalStateException("Store insert did not return the generated id"))
                    .get("id", Long.class);

            return new Store(
                    generatedId,
                    store.getOrganizationId(),
                    store.getCode(),
                    store.getName(),
                    store.getGstin(),
                    store.getPhone(),
                    store.getEmail(),
                    store.getAddressId(),
                    store.getBusinessUnitId(),
                    store.isActive(),
                    store.getCreatedAt(),
                    store.getUpdatedAt(),
                    store.getCreatedBy(),
                    store.getUpdatedBy()
            );
        } else {
            dsl.update(table("stores"))
                    .set(field("name"), store.getName())
                    .set(field("gstin"), store.getGstin())
                    .set(field("phone"), store.getPhone())
                    .set(field("email"), store.getEmail())
                    .set(field("address_id"), store.getAddressId())
                    .set(field("is_active"), store.isActive())
                    .set(field("updated_at"), store.getUpdatedAt())
                    .set(field("updated_by"), store.getUpdatedBy())
                    .where(field("id", Long.class).eq(store.getId()))
                    .and(field("organization_id", Long.class).eq(store.getOrganizationId()))
                    .execute();
            return store;
        }
    }

    private Store mapRecordToStore(Record r) {
        return new Store(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("code", String.class),
                r.get("name", String.class),
                r.get("gstin", String.class),
                r.get("phone", String.class),
                r.get("email", String.class),
                r.get("address_id", Long.class),
                r.get("business_unit_id", Long.class),
                r.get("is_active", Boolean.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class),
                r.get("created_by", Long.class),
                r.get("updated_by", Long.class)
        );
    }

    @Override
    public boolean assignBusinessUnit(Long storeId, Long organizationId, Long businessUnitId, Long updatedBy) {
        // Sets ONLY the assignment (plus audit columns): the general save() path never
        // touches business_unit_id, so neither path can silently wipe the other's value.
        int updated = dsl.update(table("stores"))
                .set(field("business_unit_id"), businessUnitId)
                .set(field("updated_at"), OffsetDateTime.now())
                .set(field("updated_by"), updatedBy)
                .where(field("id", Long.class).eq(storeId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute();
        return updated == 1;
    }

    public Integer removebyId(Long id){
        return dsl.deleteFrom(table("stores")).where("id", id).execute();
    }
}