package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.repository.AccountGroupRepository;
import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqAccountGroupRepository implements AccountGroupRepository {

    private final DSLContext dsl;
    private final DataScopeEvaluator dataScopeEvaluator;

    public JooqAccountGroupRepository(DSLContext dsl, DataScopeEvaluator dataScopeEvaluator) {
        this.dsl = dsl;
        this.dataScopeEvaluator = dataScopeEvaluator;
    }

    @Override
    public boolean existsGroupCode(String code, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("account_groups"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public boolean existsGroupId(Long id, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("account_groups"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }

    @Override
    public boolean hasChildGroups(Long id, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("account_groups"))
                .where(field("parent_id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }

    @Override
    public boolean hasAccounts(Long id, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("account_group_id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public boolean deleteGroup(Long id, Long organizationId) {
        return dsl.deleteFrom(table("account_groups"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .execute() == 1;
    }

    @Override
    public Optional<AccountGroup> findGroup(Long id, Long organizationId) {
        Record row = dsl.select().from(table("account_groups"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapGroup);
    }

    @Override
    public List<AccountGroup> listGroups(Long organizationId, int limit, int offset, DataScopeType scope) {
        return dsl.select().from(table("account_groups"))
                .where(listScopeCondition(organizationId, scope))
                .orderBy(field("code", String.class).asc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapGroup);
    }

    @Override
    public long countGroups(Long organizationId, DataScopeType scope) {
        Long count = dsl.selectCount().from(table("account_groups"))
                .where(listScopeCondition(organizationId, scope))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    private org.jooq.Condition listScopeCondition(Long organizationId, DataScopeType scope) {
        return dataScopeEvaluator.buildCondition(
                field("organization_id", Long.class),
                null,
                field("created_by", Long.class),
                null,
                scope);
    }

    @Override
    public AccountGroup createGroup(AccountGroup g) {
        try {
            Record inserted = dsl.insertInto(table("account_groups"))
                    .set(field("organization_id"), g.getOrganizationId())
                    .set(field("parent_id"), g.getParentId())
                    .set(field("code"), g.getCode())
                    .set(field("name"), g.getName())
                    .set(field("short_name"), g.getShortName())
                    .set(field("group_type"), g.getGroupType())
                    .set(field("is_system"), g.isSystem())
                    .set(field("is_active"), g.isActive())
                    .set(field("version"), g.getVersion())
                    .set(field("created_at"), g.getCreatedAt())
                    .set(field("updated_at"), g.getUpdatedAt())
                    .set(field("created_by"), g.getCreatedBy())
                    .set(field("updated_by"), g.getUpdatedBy())
                    // returning() on a plain table yields no RETURNING clause (see JooqAccountRepository).
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Account group insert returned no row");
            }
            return findGroup(inserted.get(field("id", Long.class)), g.getOrganizationId())
                    .orElseThrow(() -> new IllegalStateException("Account group was not reloaded after insert"));
        } catch (DataAccessException ex) {
            if (JooqAccountingSupport.isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(g.getCode());
            }
            throw ex;
        }
    }

    @Override
    public Optional<AccountGroup> updateGroup(AccountGroup g, Long expectedVersion) {
        int updated = dsl.update(table("account_groups"))
                .set(field("parent_id"), g.getParentId())
                .set(field("name"), g.getName())
                .set(field("short_name"), g.getShortName())
                .set(field("group_type"), g.getGroupType())
                .set(field("is_active"), g.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), g.getUpdatedAt())
                .set(field("updated_by"), g.getUpdatedBy())
                .where(field("id", Long.class).eq(g.getId()))
                .and(field("organization_id", Long.class).eq(g.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findGroup(g.getId(), g.getOrganizationId()) : Optional.empty();
    }

    private AccountGroup mapGroup(Record row) {
        return new AccountGroup(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("parent_id", Long.class), row.get("code", String.class), row.get("name", String.class),
                row.get("short_name", String.class), row.get("group_type", String.class),
                Boolean.TRUE.equals(row.get("is_system", Boolean.class)),
                Boolean.TRUE.equals(row.get("is_active", Boolean.class)), row.get("version", Long.class),
                row.get("created_at", java.time.OffsetDateTime.class),
                row.get("updated_at", java.time.OffsetDateTime.class),
                row.get("created_by", Long.class), row.get("updated_by", Long.class));
    }
}
