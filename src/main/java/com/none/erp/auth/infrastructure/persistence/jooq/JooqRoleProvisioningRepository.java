package com.none.erp.auth.infrastructure.persistence.jooq;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Provisioning-only jOOQ access for the auth-owned roles / role_permissions / user_roles
 * tables (plus the shared data_scopes lookup). Deliberately separate from the existing
 * auth repositories: onboarding provisioning needs name/code-based resolution and raw
 * inserts that the CRUD-shaped ports do not expose.
 */
@Repository
public class JooqRoleProvisioningRepository {

    private final DSLContext dsl;

    public JooqRoleProvisioningRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public List<String> findRoleNamesByOrganization(Long organizationId) {
        return dsl.select(field("name", String.class))
                .from(table("roles"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchInto(String.class);
    }

    public long insertRole(Long organizationId, String name, String code) {
        Record inserted = dsl.insertInto(table("roles"))
                .set(field("organization_id"), organizationId)
                .set(field("name"), name)
                .set(field("code"), code)
                .set(field("is_system"), true)
                .set(field("created_at"), OffsetDateTime.now())
                .set(field("updated_at"), OffsetDateTime.now())
                .returning(field("id", Long.class))
                .fetchOne();
        return inserted.get(field("id", Long.class));
    }

    public Map<String, Long> findPermissionIdsByCodes(Collection<String> codes) {
        return dsl.select(field("code", String.class), field("id", Long.class))
                .from(table("permissions"))
                .where(field("code", String.class).in(codes))
                .fetch()
                .stream()
                .collect(Collectors.toMap(
                        r -> r.get(field("code", String.class)),
                        r -> r.get(field("id", Long.class))));
    }

    public void insertRolePermissions(Long roleId, Map<Long, Long> permissionIdToDataScopeId) {
        if (permissionIdToDataScopeId.isEmpty()) {
            return;
        }
        var insertStep = dsl.insertInto(table("role_permissions"),
                field("role_id"), field("permission_id"), field("data_scope_id"));
        for (Map.Entry<Long, Long> entry : permissionIdToDataScopeId.entrySet()) {
            insertStep = insertStep.values(roleId, entry.getKey(), entry.getValue());
        }
        insertStep.onConflictDoNothing().execute();
    }

    public Optional<Long> findRoleIdByOrganizationAndName(Long organizationId, String name) {
        return Optional.ofNullable(dsl.select(field("id", Long.class))
                .from(table("roles"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("name", String.class).eq(name))
                .fetchOne(field("id", Long.class)));
    }

    public void insertUserRole(Long userId, Long roleId) {
        dsl.insertInto(table("user_roles"), field("user_id"), field("role_id"), field("created_at"))
                .values(userId, roleId, OffsetDateTime.now())
                .onConflictDoNothing()
                .execute();
    }

    public Long findDataScopeIdByCode(String code) {
        return dsl.select(field("id", Long.class))
                .from(table("data_scopes"))
                .where(field("code", String.class).eq(code))
                .fetchOne(field("id", Long.class));
    }
}
