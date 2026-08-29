package com.none.erp.register.infrastructure.persistence.jooq;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.repository.RegisterRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.store.domain.model.Store;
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
public class JooqRegisterRepository implements RegisterRepository {

    private final DSLContext dsl;
    private final DataScopeEvaluator dataScopeEvaluator;

    public JooqRegisterRepository(DSLContext dsl, DataScopeEvaluator dataScopeEvaluator) {
        this.dsl = dsl;
        this.dataScopeEvaluator = dataScopeEvaluator;
    }

    @Override
    public Optional<Register> findByIdAndStoreId(Long id, Long storeId) {
        return dsl.selectFrom(table("registers"))
                .where(field("id", Long.class).eq(id))
                .and(field("store_id", Long.class).eq(storeId))
                .fetchOptional()
                .map(this::mapRecordToRegister);
    }

    @Override
    public Optional<Register> findByCodeAndStoreId(String code, Long storeId) {
        return dsl.selectFrom(table("registers"))
                .where(field("code", String.class).eq(code))
                .and(field("store_id", Long.class).eq(storeId))
                .fetchOptional()
                .map(this::mapRecordToRegister);
    }

    @Override
    public ResponseDto.PageResult<Register> findAllByStoreId(Long organizationId, Long storeId, String search, int limit, int offset, DataScopeType evaluatedScope) {
        Condition condition = dataScopeEvaluator.buildCondition(
                DSL.field("organization_id", Long.class),
                DSL.field("store_id", Long.class),
                DSL.field("created_by", Long.class),
                null,
                evaluatedScope
        );

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("code", String.class).likeIgnoreCase(searchPattern)
                            .or(field("name", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Register> content = dsl.selectFrom(table("registers"))
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToRegister);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("registers")).where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long countByStoreId(Long storeId) {
        Long count = dsl.selectCount()
                .from(table("registers"))
                .where(field("store_id", Long.class).eq(storeId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByCodeAndStoreId(String code, Long storeId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("registers"))
                        .where(field("code", String.class).eq(code))
                        .and(field("store_id", Long.class).eq(storeId))
        );
    }

    @Override
    public Register save(Register register) {
        if (register.getId() == null) {
            // Explicitly capture the record returned by INSERT
            Record resultRecord =null;
            try {
                resultRecord = dsl.insertInto(table("registers"))
                        .set(field("organization_id"), register.getOrganizationId())
                        .set(field("store_id"), register.getStoreId())
                        .set(field("code"), register.getCode())
                        .set(field("name"), register.getName())
                        .set(field("warehouse_id"), register.getWarehouseId())
                        .set(field("cash_account_id"), register.getCashAccountId())
                        .set(field("default_price_list_id"), register.getDefaultPriceListId())
                        .set(field("device_id"), register.getDeviceId())
                        .set(field("is_active"), register.isActive())
                        .set(field("created_by"), register.getCreatedBy())
                        .set(field("updated_by"), register.getUpdatedBy())
                        .set(field("created_at"), register.getCreatedAt())
                        .set(field("updated_at"), register.getUpdatedAt())
                        .returning(field("id", Long.class))
                        .fetchOne();
            } catch (RuntimeException e) {
                throw new RuntimeException(e);
            }

            if (resultRecord == null || resultRecord.get("id", Long.class) == null) {
                throw new IllegalStateException("Failed to insert register record into database.");
            }

            Long generatedId = resultRecord.get("id", Long.class);

            return new Register(
                    generatedId,
                    register.getOrganizationId(),
                    register.getStoreId(),
                    null,
                    register.getCode(),
                    register.getName(),
                    register.getWarehouseId(),
                    register.getCashAccountId(),
                    register.getDefaultPriceListId(),
                    register.getDeviceId(),
                    register.isActive(),
                    register.getCreatedBy(),
                    register.getUpdatedBy(),
                    register.getCreatedAt(),
                    register.getUpdatedAt()
            );
        } else {
            int rowsUpdated = dsl.update(table("registers"))
                    .set(field("name"), register.getName())
                    .set(field("warehouse_id"), register.getWarehouseId())
                    .set(field("cash_account_id"), register.getCashAccountId())
                    .set(field("default_price_list_id"), register.getDefaultPriceListId())
                    .set(field("device_id"), register.getDeviceId())
                    .set(field("is_active"), register.isActive())
                    .set(field("updated_by"), register.getUpdatedBy())
                    .set(field("updated_at"), register.getUpdatedAt())
                    .where(field("id", Long.class).eq(register.getId()))
                    .and(field("store_id", Long.class).eq(register.getStoreId()))
                    .execute();

            if (rowsUpdated == 0) {
                throw new IllegalArgumentException("Register update failed. Record not found for ID: " + register.getId());
            }

            return register;
        }
    }

    @Override
    public boolean deleteByIdAndStoreId(Long id, Long storeId) {
        return dsl.deleteFrom(table("registers"))
                .where(field("id", Long.class).eq(id))
                .and(field("store_id", Long.class).eq(storeId))
                .execute() > 0;
    }

    private Register mapRecordToRegister(Record r) {
        return new Register(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("store_id", Long.class),
                null,
                r.get("code", String.class),
                r.get("name", String.class),
                r.get("warehouse_id", Long.class),
                r.get("cash_account_id", Long.class),
                r.get("default_price_list_id", Long.class),
                r.get("device_id", String.class),
                r.get("is_active", Boolean.class),
                r.get("created_by", Long.class),
                r.get("updated_by", Long.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }

    @Override
    public Optional<Register> findByIdAndStoreIdOrgId(Long id, Long storeId, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        condition = condition.and(field("store_id").eq(storeId));

        return dsl.selectFrom(table("registers"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToRegister);
    }
}
