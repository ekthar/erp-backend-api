package com.ruledbooks.erp.auth.infrastructure.persistence.jooq;

import com.ruledbooks.erp.auth.domain.model.Permission;
import com.ruledbooks.erp.auth.domain.repository.PermissionRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPermissionRepository implements PermissionRepository {

    private final DSLContext dsl;

    public JooqPermissionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public Permission save(Permission permission) {
        if (permission.getId() == null) {
            // Insert
            Record record = dsl.insertInto(table("permissions"))
                    .set(field("code"), permission.getCode())
                    .set(field("module"), permission.getModule())
                    .set(field("description"), permission.getDescription())
                    .onConflict(field("code"))
                    .doNothing()
                    .returning(field("id"), field("created_at"))
                    .fetchOne();

            if (record != null) {
                permission.setId(record.get(field("id"), Long.class));
                permission.setCreatedAt(record.get(field("created_at"), OffsetDateTime.class));
            }
        } else {
            // Update
            dsl.update(table("permissions"))
                    .set(field("module"), permission.getModule())
                    .set(field("description"), permission.getDescription())
                    .where(field("id").eq(permission.getId()))
                    .execute();
        }
        return permission;
    }

    @Override
    public Optional<Permission> findById(Long id) {
        return dsl.selectFrom(table("permissions"))
                .where(field("id").eq(id))
                .fetchOptional(this::mapToPermission);
    }

    @Override
    public Optional<Permission> findByCode(String code) {
        return dsl.selectFrom(table("permissions"))
                .where(field("code").eq(code))
                .fetchOptional(this::mapToPermission);
    }

    @Override
    public List<Permission> findAll() {
        return dsl.selectFrom(table("permissions"))
                .orderBy(field("module").asc(), field("code").asc())
                .fetch(this::mapToPermission);
    }

    @Override
    public List<Permission> findByModule(String module) {
        return dsl.selectFrom(table("permissions"))
                .where(field("module").eq(module))
                .orderBy(field("code").asc())
                .fetch(this::mapToPermission);
    }

    @Override
    public List<String> findPermissionCodesByUserId(Long userId) {
        return dsl.selectDistinct(field("p.code", String.class))
                .from(table("user_roles").as("ur"))
                .join(table("role_permissions").as("rp"))
                .on(field("ur.role_id").eq(field("rp.role_id")))
                .join(table("permissions").as("p"))
                .on(field("rp.permission_id").eq(field("p.id")))
                .where(field("ur.user_id").eq(userId))
                .fetchInto(String.class);
    }

    @Override
    public List<Permission> findPermissionsByRoleId(Long roleId) {
        return dsl.select(field("p.id"), field("p.code"), field("p.module"), field("p.description"), field("p.created_at"))
                .from(table("role_permissions").as("rp"))
                .join(table("permissions").as("p"))
                .on(field("rp.permission_id").eq(field("p.id")))
                .where(field("rp.role_id").eq(roleId))
                .fetch(this::mapToPermission);
    }

    @Override
    @Transactional
    public void assignPermissionsToRole(Long roleId, Set<Long> permissionIds) {
        // 1. Clear existing assignments for sync
        revokeAllPermissionsFromRole(roleId);

        if (permissionIds == null || permissionIds.isEmpty()) {
            return;
        }

        // 2. Batch insert new assignments
        var insertStep = dsl.insertInto(table("role_permissions"), field("role_id"), field("permission_id"));
        for (Long permId : permissionIds) {
            insertStep.values(roleId, permId);
        }
        insertStep.onConflictDoNothing().execute();
    }

    @Override
    @Transactional
    public void revokeAllPermissionsFromRole(Long roleId) {
        dsl.deleteFrom(table("role_permissions"))
                .where(field("role_id").eq(roleId))
                .execute();
    }

    public List<String> findPermissionCodesByOrgIdAndUserId(Long orgId, Long userId) {
        return dsl.selectDistinct(field("p.code", String.class))
                .from(table("user_roles").as("ur"))
                .join(table("role_permissions").as("rp"))
                .on(field("ur.role_id").eq(field("rp.role_id")))
                .join(table("permissions").as("p"))
                .on(field("rp.permission_id").eq(field("p.id")))
                .join(table("users").as("u"))
                .on(field("u.id").eq(field("ur.user_id")))
                .where(field("ur.user_id", Long.class).eq(userId))
                .and(field("u.organization_id", Long.class).eq(orgId)) // Use .and() to chain conditions
                .fetchInto(String.class);
    }

    // Helper mapper from jOOQ Record to Domain Entity
    private Permission mapToPermission(Record record) {
        return new Permission(
                record.get(field("id"), Long.class),
                record.get(field("code"), String.class),
                record.get(field("module"), String.class),
                record.get(field("description"), String.class),
                record.get(field("created_at"), OffsetDateTime.class)
        );
    }
}