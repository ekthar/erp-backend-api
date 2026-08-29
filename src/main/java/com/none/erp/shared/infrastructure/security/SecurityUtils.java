package com.none.erp.shared.infrastructure.security;

import com.none.erp.shared.domain.security.DataScopeType;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Component
public class SecurityUtils {

    private final DSLContext dsl;

    public SecurityUtils(DSLContext dsl) {
        this.dsl = dsl;
    }

    /**
     * Resolves the highest hierarchy DataScopeType for the current user and given permission.
     * Hierarchy: ALL > ORGANIZATION > DEPARTMENT > CREATED_OR_ASSIGNED > ASSIGNED_TO > CREATED_BY
     *
     * @param permissionCode E.g., "registers:read", "payments:process"
     * @return Resolved DataScopeType for database filtering
     */
    public DataScopeType resolveDataScopeForPermission(String permissionCode) {
        // 1. Super Admin always bypasses to ALL
        if (CurrentUserContext.isSuperAdmin()) {
            return DataScopeType.ALL;
        }

        Optional<Long> userIdOpt = CurrentUserContext.getCurrentUserId();
        Optional<Long> orgIdOpt = CurrentUserContext.getCurrentOrganizationId();

        if (userIdOpt.isEmpty() || orgIdOpt.isEmpty()) {
            return DataScopeType.CREATED_BY; // Conservative fallback for unauthenticated/missing context
        }

        Long userId = userIdOpt.get();
        Long orgId = orgIdOpt.get();

        // 2. Fetch all scope codes assigned to the user's active roles for this specific permission
        // Query joins: user_roles -> roles -> role_permissions -> permissions & data_scopes
        List<String> scopeCodes = dsl.select(field("ds.code", String.class))
                .from(table("user_roles").as("ur"))
                .join(table("roles").as("rl")).on(field("rl.id").eq(field("ur.role_id")))
                .join(table("role_permissions").as("rp")).on(field("ur.role_id").eq(field("rp.role_id")))
                .join(table("permissions").as("p")).on(field("rp.permission_id").eq(field("p.id")))
                .join(table("data_scopes").as("ds")).on(field("rp.data_scope_id").eq(field("ds.id")))
                .where(field("ur.user_id").eq(userId))
                .and(field("rl.organization_id").eq(orgId))
                .and(field("p.code").eq(permissionCode))
                .fetchInto(String.class);

        // 3. Evaluate highest priority scope from returned permissions
        return determineHighestScope(scopeCodes);
    }

    private DataScopeType determineHighestScope(List<String> scopeCodes) {
        if (scopeCodes.contains("ALL")) {
            return DataScopeType.ALL;
        }
        if (scopeCodes.contains("ORGANIZATION")) {
            return DataScopeType.ORGANIZATION;
        }
        if (scopeCodes.contains("DEPARTMENT")) {
            return DataScopeType.DEPARTMENT;
        }
        if (scopeCodes.contains("CREATED_OR_ASSIGNED")) {
            return DataScopeType.CREATED_OR_ASSIGNED;
        }
        if (scopeCodes.contains("ASSIGNED_TO")) {
            return DataScopeType.ASSIGNED_TO;
        }
        if (scopeCodes.contains("CREATED_BY")) {
            return DataScopeType.CREATED_BY;
        }
        // Fallback default if role assignment has no explicit data scope bound
        return DataScopeType.CREATED_BY;
    }
}