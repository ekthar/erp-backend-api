package com.none.erp.accounting.infrastructure.persistence.jooq;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Provisioning-only jOOQ access for the accounting-owned account_groups/accounts tables.
 * Deliberately separate from {@link JooqAccountingRepository}: the domain port is shaped
 * around CRUD use cases (no lookup-by-code), while onboarding provisioning needs
 * code-based resolution and raw inserts with generated-id return.
 */
@Repository
public class JooqChartOfAccountsProvisioningRepository {

    private final DSLContext dsl;

    public JooqChartOfAccountsProvisioningRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public boolean hasAnyGroup(Long organizationId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("account_groups"))
                .where(field("organization_id", Long.class).eq(organizationId)));
    }

    public Optional<Long> findGroupIdByCode(Long organizationId, String code) {
        return Optional.ofNullable(dsl.select(field("id", Long.class))
                .from(table("account_groups"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code))
                .fetchOne(field("id", Long.class)));
    }

    public long insertGroup(Long organizationId, Long parentId, String code, String name,
                            String groupType, Long actorId) {
        Record inserted = dsl.insertInto(table("account_groups"))
                .set(field("organization_id"), organizationId)
                .set(field("parent_id"), parentId)
                .set(field("code"), code)
                .set(field("name"), name)
                .set(field("group_type"), groupType)
                .set(field("is_system"), true)
                .set(field("created_by"), actorId)
                .set(field("updated_by"), actorId)
                .returning(field("id", Long.class))
                .fetchOne();
        return inserted.get(field("id", Long.class));
    }

    public Optional<Long> findAccountIdByCode(Long organizationId, String code) {
        return Optional.ofNullable(dsl.select(field("id", Long.class))
                .from(table("accounts"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code))
                .fetchOne(field("id", Long.class)));
    }

    public long insertAccount(Long organizationId, Long groupId, String code, String name,
                              String accountType, String currency, boolean isControlAccount,
                              Long actorId) {
        Record inserted = dsl.insertInto(table("accounts"))
                .set(field("organization_id"), organizationId)
                .set(field("account_group_id"), groupId)
                .set(field("code"), code)
                .set(field("name"), name)
                .set(field("account_type"), accountType)
                .set(field("currency"), currency)
                .set(field("is_control_account"), isControlAccount)
                .set(field("created_by"), actorId)
                .set(field("updated_by"), actorId)
                .returning(field("id", Long.class))
                .fetchOne();
        return inserted.get(field("id", Long.class));
    }

    public Map<String, Long> findAccountIdsByCodes(Long organizationId, List<String> codes) {
        return dsl.select(field("code", String.class), field("id", Long.class))
                .from(table("accounts"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).in(codes))
                .fetch()
                .stream()
                .collect(Collectors.toMap(
                        r -> r.get(field("code", String.class)),
                        r -> r.get(field("id", Long.class))));
    }
}
