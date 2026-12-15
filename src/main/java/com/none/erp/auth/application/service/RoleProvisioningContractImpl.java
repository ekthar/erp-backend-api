package com.none.erp.auth.application.service;

import com.none.erp.auth.contract.RoleProvisioningContract;
import com.none.erp.auth.infrastructure.persistence.jooq.JooqRoleProvisioningRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Default implementation of the cross-module role provisioning contract. Creates the
 * system roles from the V3 seed (Organization Admin, Store Manager, POS Cashier,
 * Inventory Manager, Financial Accountant) for a newly created organization and assigns
 * the standard permission codes with the ORGANIZATION data scope, mirroring the V85/V87
 * migration conventions (role_permissions rows carry data_scope_id = ORGANIZATION).
 *
 * <p>Note: V3 itself only creates the role rows (no permission assignments were seeded
 * for these roles); the permission lists below encode the role-appropriate baseline the
 * seed roles were always meant to carry. Unknown permission codes (not yet present in
 * the permissions table) are skipped rather than failing onboarding.
 *
 * <p>Role codes are globally unique (roles.code), so provisioned roles get a
 * deterministic org-suffixed code (e.g. ORGANIZATION_ADMIN_42); the (organization_id,
 * name) uniqueness is the idempotency guard.
 */
@Service
public class RoleProvisioningContractImpl implements RoleProvisioningContract {

    private static final Logger log = LoggerFactory.getLogger(RoleProvisioningContractImpl.class);

    private static final String DATA_SCOPE_ORGANIZATION = "ORGANIZATION";

    private record RoleSpec(String name, List<String> permissionCodes) {
    }

    private static final List<RoleSpec> SYSTEM_ROLES = List.of(
            new RoleSpec("Organization Admin", List.of(
                    "organizations:view", "organizations:access", "organizations:update",
                    "stores:create", "stores:read", "stores:update", "stores:remove",
                    "users:read", "users:write", "users:create", "users:update", "users:delete",
                    "registers:create", "registers:read", "registers:update", "registers:delete",
                    "register-sessions:create", "register-sessions:read", "register-sessions:update",
                    "register-sessions:verify",
                    "sales:access", "sales:create", "sales:read", "sales:complete", "sales:return",
                    "sales:void", "sales:recalculate",
                    "refunds:create", "refunds:read", "refunds:update",
                    "payments:create", "payments:read", "payments:update", "payments:delete",
                    "payment_methods:read", "payment_methods:create", "payment_methods:update",
                    "payment_transactions:read",
                    "purchasing:payables", "purchasing:over-receipt",
                    "products:access", "products:create", "products:read", "products:update",
                    "products:activate", "products:deactivate",
                    "variants:access", "variants:create", "variants:read", "variants:update",
                    "categories:access", "categories:create", "categories:read", "categories:update",
                    "brands:access", "brands:create", "brands:read", "brands:update",
                    "units:access", "units:create", "units:read", "units:update",
                    "batches:access", "batches:create", "batches:read", "batches:update",
                    "inventory:read", "inventory:write", "inventory:view",
                    "warehouses:access", "warehouses:create", "warehouses:read", "warehouses:update",
                    "warehouses:activate", "warehouses:deactivate",
                    "stock-adjustments:access", "stock-adjustments:create", "stock-adjustments:read",
                    "stock-adjustments:update", "stock-adjustments:approve",
                    "stock-transfers:access", "stock-transfers:create", "stock-transfers:read",
                    "stock-transfers:update", "stock-transfers:ship", "stock-transfers:receive",
                    "customers:access", "customers:create", "customers:read", "customers:update",
                    "customers:activate", "customers:deactivate",
                    "suppliers:access", "suppliers:create", "suppliers:read", "suppliers:update",
                    "suppliers:activate", "suppliers:deactivate",
                    "parties:access", "parties:create", "parties:read", "parties:update",
                    "pricing:calculate", "promotions:access", "promotions:read",
                    "coupons:read", "loyalty:read",
                    "tax:calculate", "tax:configure",
                    "accounting:read", "accounting:manage", "accounting:post",
                    "pdc:read", "pdc:manage", "pdc:clear",
                    "reports:read", "reports:manage",
                    "employees:read", "employees:create", "employees:update",
                    "sync:read", "sync:write"
            )),
            new RoleSpec("Store Manager", List.of(
                    "stores:read", "stores:update",
                    "registers:create", "registers:read", "registers:update",
                    "register-sessions:create", "register-sessions:read", "register-sessions:update",
                    "register-sessions:verify",
                    "sales:access", "sales:create", "sales:read", "sales:complete", "sales:return",
                    "sales:void",
                    "refunds:create", "refunds:read",
                    "payments:create", "payments:read",
                    "customers:access", "customers:create", "customers:read", "customers:update",
                    "products:access", "products:read", "variants:read", "batches:read", "units:read",
                    "inventory:read", "inventory:write",
                    "warehouses:access", "warehouses:read",
                    "stock-adjustments:access", "stock-adjustments:create", "stock-adjustments:read",
                    "stock-transfers:access", "stock-transfers:create", "stock-transfers:read",
                    "stock-transfers:ship", "stock-transfers:receive",
                    "reports:read", "employees:read", "pricing:calculate"
            )),
            new RoleSpec("POS Cashier", List.of(
                    "sales:access", "sales:create", "sales:read", "sales:complete",
                    "customers:access", "customers:create", "customers:read",
                    "products:read", "variants:read", "units:read",
                    "inventory:read",
                    "registers:read", "register-sessions:read",
                    "payments:create", "payments:read",
                    "coupons:validate", "coupons:redeem",
                    "pricing:calculate"
            )),
            new RoleSpec("Inventory Manager", List.of(
                    "inventory:read", "inventory:write", "inventory:view",
                    "products:access", "products:read", "products:update", "products:activate",
                    "variants:access", "variants:create", "variants:read", "variants:update",
                    "batches:access", "batches:create", "batches:read", "batches:update",
                    "units:read",
                    "warehouses:access", "warehouses:create", "warehouses:read", "warehouses:update",
                    "warehouses:activate", "warehouses:deactivate",
                    "stock-adjustments:access", "stock-adjustments:create", "stock-adjustments:read",
                    "stock-adjustments:update", "stock-adjustments:approve",
                    "stock-transfers:access", "stock-transfers:create", "stock-transfers:read",
                    "stock-transfers:update", "stock-transfers:ship", "stock-transfers:receive",
                    "reports:read"
            )),
            new RoleSpec("Financial Accountant", List.of(
                    "accounting:read", "accounting:manage", "accounting:post",
                    "pdc:read", "pdc:manage", "pdc:clear",
                    "payments:read", "payment_transactions:read", "payment_methods:read",
                    "sales:read", "purchasing:payables",
                    "tax:calculate", "tax:configure",
                    "reports:read", "customers:read", "suppliers:read",
                    "stock-adjustments:read"
            ))
    );

    private final JooqRoleProvisioningRepository repository;

    public RoleProvisioningContractImpl(JooqRoleProvisioningRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public List<String> provisionSystemRoles(Long organizationId) {
        List<String> existing = repository.findRoleNamesByOrganization(organizationId);
        Long dataScopeId = repository.findDataScopeIdByCode(DATA_SCOPE_ORGANIZATION);

        List<String> created = new ArrayList<>();
        for (RoleSpec role : SYSTEM_ROLES) {
            if (existing.contains(role.name())) {
                continue;
            }
            long roleId = repository.insertRole(organizationId, role.name(), roleCode(role.name(), organizationId));
            Map<String, Long> byCode = repository.findPermissionIdsByCodes(role.permissionCodes());
            Map<Long, Long> permissionIds = new LinkedHashMap<>();
            for (String code : role.permissionCodes()) {
                Long permissionId = byCode.get(code);
                if (permissionId == null) {
                    log.warn("Permission code {} not found; skipping for role {} of organization {}",
                            code, role.name(), organizationId);
                    continue;
                }
                permissionIds.put(permissionId, dataScopeId);
            }
            repository.insertRolePermissions(roleId, permissionIds);
            created.add(role.name());
        }
        return created;
    }

    @Override
    @Transactional
    public void assignRoleToUser(Long organizationId, Long userId, String roleName) {
        Long roleId = repository.findRoleIdByOrganizationAndName(organizationId, roleName)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Role '" + roleName + "' does not exist for organization " + organizationId));
        repository.insertUserRole(userId, roleId);
    }

    private String roleCode(String roleName, Long organizationId) {
        String normalized = roleName.toUpperCase().replaceAll("[^A-Z0-9]+", "_");
        return normalized + "_" + organizationId;
    }
}
